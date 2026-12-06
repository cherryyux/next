package com.cherryyux.next;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.NotificationManager;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import android.os.Environment;
import androidx.core.content.FileProvider;
import java.io.File;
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

    /* The APK is fetched by the app itself: the system download manager sometimes queues it and never starts. */
    private static volatile String dlState = "none";
    private static volatile long dlDone = 0, dlTotal = -1;
    private static volatile int dlReason = 0;
    private static volatile Thread dlThread = null;

    /** Starts downloading the newest APK; the page polls updateStatus. */
    @PluginMethod
    public void installUpdate(PluginCall call) {
        Context c = getContext();
        String url = call.getString("url");
        if (url == null) {
            call.reject("no url");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
            open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName())));
            JSObject o = new JSObject();
            o.put("needsPermission", true);
            call.resolve(o);
            return;
        }
        dropOldDownload(c);
        Thread t = dlThread;
        if (t != null && t.isAlive()) {
            call.resolve(new JSObject());
            return;
        }
        final Context app = c.getApplicationContext();
        dlState = "waiting";
        dlDone = 0;
        dlTotal = -1;
        dlReason = 0;
        app.getSharedPreferences(Run.PREFS, Context.MODE_PRIVATE).edit().putBoolean("updReady", false).commit();
        t = new Thread(() -> fetch(app, url), "next-update");
        dlThread = t;
        t.start();
        call.resolve(new JSObject());
    }

    private static void fetch(Context c, String url) {
        File apk = updateFile(c);
        File part = new File(apk.getParentFile(), "next-update.part");
        HttpURLConnection con = null;
        try {
            if (apk.getParentFile() != null) apk.getParentFile().mkdirs();
            if (apk.exists()) apk.delete();
            String where = url;
            int code = 0;
            for (int hop = 0; hop < 6; hop++) {
                con = (HttpURLConnection) new URL(where).openConnection();
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(20000);
                con.setReadTimeout(30000);
                con.setRequestProperty("User-Agent", "Next-app");
                code = con.getResponseCode();
                if (code >= 300 && code < 400 && con.getHeaderField("Location") != null) {
                    where = new URL(new URL(where), con.getHeaderField("Location")).toString();
                    con.disconnect();
                    con = null;
                    continue;
                }
                break;
            }
            if (con == null || code != 200) {
                dlReason = code;
                dlState = "failed";
                return;
            }
            dlTotal = con.getContentLengthLong();
            dlState = "running";
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                long got = 0;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    got += n;
                    dlDone = got;
                }
            }
            if (dlTotal > 0 && dlDone != dlTotal) {
                dlReason = -2;
                dlState = "failed";
                part.delete();
                return;
            }
            if (!part.renameTo(apk)) {
                dlReason = -3;
                dlState = "failed";
                return;
            }
            c.getSharedPreferences(Run.PREFS, Context.MODE_PRIVATE).edit().putBoolean("updReady", true).commit();
            dlState = "done";
        } catch (Exception e) {
            dlReason = -1;
            dlState = "failed";
            part.delete();
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Clears a download left in the system download manager by older versions. */
    private static void dropOldDownload(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences(Run.PREFS, Context.MODE_PRIVATE);
        long old = p.getLong("updId", -1);
        if (old < 0) return;
        try {
            ((DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE)).remove(old);
        } catch (Exception ignored) {
        }
        p.edit().remove("updId").commit();
    }

    private static File updateFile(Context c) {
        return new File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "next-update.apk");
    }

    /** state: none, waiting, running, done, failed; with bytes so far, total and the failure reason. */
    @PluginMethod
    public void updateStatus(PluginCall call) {
        Context c = getContext();
        dropOldDownload(c);
        JSObject o = new JSObject();
        String st = dlState;
        if ("none".equals(st) && c.getSharedPreferences(Run.PREFS, Context.MODE_PRIVATE).getBoolean("updReady", false)) st = "done";
        if ("done".equals(st) && !updateFile(c).exists()) st = "none";
        o.put("state", st);
        o.put("done", dlDone);
        o.put("total", dlTotal);
        o.put("reason", dlReason);
        call.resolve(o);
    }

    /** Opens Android's installer for the downloaded APK. */
    @PluginMethod
    public void openUpdate(PluginCall call) {
        Context c = getContext();
        try {
            File apk = updateFile(c);
            if (!apk.exists()) {
                call.reject("no file");
                return;
            }
            Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".fileprovider", apk);
            Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity a = getActivity();
            if (a != null) a.startActivity(install);
            else c.startActivity(install);
            call.resolve(new JSObject());
        } catch (Exception e) {
            call.reject(e.getMessage() == null ? "could not open the installer" : e.getMessage());
        }
    }

    @PluginMethod
    public void keep(PluginCall call) {
        apply(call, "keep");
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
