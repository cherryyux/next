package com.cherryyux.next;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

/** Buttons on the notifications: next, hold, keep, extend, pause, resume, stop. */
public class ActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (a == null) return;
        a = a.substring(a.lastIndexOf('.') + 1);
        try {
            JSONObject r = Run.act(c, a, null, 300);
            Run.sync(c, r);
            if (r != null && "done".equals(r.optString("ph"))) Run.doneNote(c, r);
            NextTimerPlugin.emit(r);
        } catch (Exception ignored) {
            // keep the last saved state
        }
    }
}
