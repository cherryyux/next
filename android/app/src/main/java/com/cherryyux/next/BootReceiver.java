package com.cherryyux.next;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

/** Alarms are cleared on reboot and on app update: set them again from the saved state. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        try {
            JSONObject r = Run.act(c, "check", null, 0);
            Run.sync(c, r);
        } catch (Exception ignored) {
            // nothing saved
        }
    }
}
