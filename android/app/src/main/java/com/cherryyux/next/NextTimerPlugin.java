package com.cherryyux.next;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.app.NotificationManagerCompat;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(
    name = "NextTimer",
    permissions = { @Permission(alias = "notifications", strings = { Manifest.permission.POST_NOTIFICATIONS }) }
)
public class NextTimerPlugin extends Plugin {
    static volatile NextTimerPlugin instance;

    @Override
    public void load() {
        instance = this;
    }

    @Override
    protected void handleOnDestroy() {
        if (instance == this) instance = null;
    }

    static JSObject wrap(JSONObject r) {
        JSObject o = new JSObject();
        try {
            o.put("run", r == null ? JSONObject.NULL : new JSObject(r.toString()));
        } catch (Exception e) {
            o.put("run", JSONObject.NULL);
        }
        return o;
    }

    /** Called from the receivers so an open app updates at once. */
    static void emit(JSONObject r) {
        NextTimerPlugin p = instance;
        if (p == null) return;
        p.notifyListeners("change", wrap(r));
        p.lockScreen(r);
    }

    void lockScreen(JSONObject r) {
        final boolean on = r != null && "ring".equals(r.optString("ph"));
        final Activity a = getActivity();
        if (a != null) a.runOnUiThread(() -> MainActivity.showOverLock(a, on));
    }

    private void apply(PluginCall call, String action) {
        try {
            JSONArray q = null;
            JSArray arr = call.getArray("queue");
            if (arr != null) q = new JSONArray(arr.toString());
            Double sec = call.getDouble("sec", 300.0);
            String before = String.valueOf(Run.load(getContext()));
            JSONObject r = Run.act(getContext(), action, q, sec == null ? 300 : Math.round(sec), call.getString("id"));
            // opening the app must not restart an alarm that is already ringing
            Run.sync(getContext(), r, !"check".equals(action) || !before.equals(String.valueOf(r)));
            lockScreen(r);
            call.resolve(wrap(r));
        } catch (Exception e) {
            call.reject(e.getMessage() == null ? "error" : e.getMessage());
        }
    }

    @PluginMethod
    public void get(PluginCall call) {
        apply(call, "check");
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notifications") != PermissionState.GRANTED) {
            requestPermissionForAlias("notifications", call, "startAfterPermission");
        } else {
            apply(call, "start");
        }
    }

    @PermissionCallback
    private void startAfterPermission(PluginCall call) {
        apply(call, "start");
    }

    @PluginMethod
    public void pause(PluginCall call) {
        apply(call, "pause");
    }

    @PluginMethod
    public void resume(PluginCall call) {
        apply(call, "resume");
    }

    @PluginMethod
    public void extend(PluginCall call) {
        apply(call, "extend");
    }

    @PluginMethod
    public void next(PluginCall call) {
        apply(call, "next");
    }

    @PluginMethod
    public void hold(PluginCall call) {
        apply(call, "hold");
    }

    @PluginMethod
    public void undone(PluginCall call) {
        apply(call, "undone");
    }

    @PluginMethod
    public void redo(PluginCall call) {
        apply(call, "redo");
    }

    @PluginMethod
    public void stop(PluginCall call) {
        apply(call, "stop");
    }

    @PluginMethod
    public void queue(PluginCall call) {
        apply(call, "queue");
    }

    private JSObject statusObj() {
        Context c = getContext();
        JSObject o = new JSObject();
        o.put("notifications", NotificationManagerCompat.from(c).areNotificationsEnabled() && Run.canNotify(c));
        o.put("exact", Run.canExact(c));
        boolean fs = true;
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            fs = nm == null || nm.canUseFullScreenIntent();
        }
        o.put("fullScreen", fs);
        return o;
    }

    @PluginMethod
    public void status(PluginCall call) {
        call.resolve(statusObj());
    }

    private void open(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Exception e) {
            Intent d = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getContext().getPackageName()));
            d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                getContext().startActivity(d);
            } catch (Exception ignored) {
                // no settings screen
            }
        }
    }

    private void openNotificationSettings() {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        i.putExtra(Settings.EXTRA_APP_PACKAGE, getContext().getPackageName());
        open(i);
    }

    @PluginMethod
    public void request(PluginCall call) {
        String what = call.getString("what", "");
        String pkg = "package:" + getContext().getPackageName();
        if ("notifications".equals(what)) {
            if (Build.VERSION.SDK_INT >= 33 && getPermissionState("notifications") != PermissionState.GRANTED) {
                requestPermissionForAlias("notifications", call, "requestAfterPermission");
                return;
            }
            openNotificationSettings();
        } else if ("fullScreen".equals(what) && Build.VERSION.SDK_INT >= 34) {
            open(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse(pkg)));
        } else if ("exact".equals(what) && Build.VERSION.SDK_INT >= 31) {
            open(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse(pkg)));
        }
        call.resolve(statusObj());
    }

    @PermissionCallback
    private void requestAfterPermission(PluginCall call) {
        if (getPermissionState("notifications") != PermissionState.GRANTED) openNotificationSettings();
        call.resolve(statusObj());
    }
}
