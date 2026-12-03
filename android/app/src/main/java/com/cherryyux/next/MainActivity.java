package com.cherryyux.next;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;

import com.getcapacitor.BridgeActivity;

import org.json.JSONObject;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(NextTimerPlugin.class);
        super.onCreate(savedInstanceState);
        if (getIntent() != null && getIntent().getBooleanExtra("ring", false)) showOverLock(this, true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getBooleanExtra("ring", false)) showOverLock(this, true);
    }

    @Override
    public void onResume() {
        super.onResume();
        JSONObject r = Run.load(this);
        showOverLock(this, r != null && "ring".equals(r.optString("ph")));
    }

    /** While the alarm rings the app may show on top of the lock screen; otherwise it behaves normally. */
    static void showOverLock(Activity a, boolean on) {
        if (Build.VERSION.SDK_INT >= 27) {
            a.setShowWhenLocked(on);
            a.setTurnScreenOn(on);
        } else {
            int f = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON;
            if (on) a.getWindow().addFlags(f);
            else a.getWindow().clearFlags(f);
        }
    }
}
