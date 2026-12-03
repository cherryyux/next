package com.cherryyux.next;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

/** Fires when the current task's time is up. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        try {
            JSONObject r = Run.act(c, "check", null, 0);
            Run.sync(c, r);
            NextTimerPlugin.emit(r);
        } catch (Exception ignored) {
            // nothing useful to do from a broadcast
        }
    }
}
