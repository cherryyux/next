package com.cherryyux.next;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/**
 * The running session: the same state machine as the web engine in www/index.html,
 * kept in SharedPreferences so alarms and notification buttons work while the app is closed.
 */
public final class Run {
    static final String PREFS = "next";
    static final String KEY = "run";
    static final String CH_RUN = "run";
    static final String CH_RING = "ring1";
    static final int N_RUN = 1, N_RING = 2, N_DONE = 3;
    /** After this long past the end, the app greets you instead of ringing. */
    static final long STALE_MS = 15 * 60 * 1000L;
    /** While counting extra time, asks "still going?" this often. */
    static final long CHECK_MS = 20 * 60 * 1000L;
    static final long[] VIBE = { 0, 600, 400, 600, 400, 600 };
    static final int[] COL = { 0xFF8F3DFF, 0xFFB84DFF, 0xFFE83AD6, 0xFFFF1F8E, 0xFFFF2A6D, 0xFFFF5E3A, 0xFFFF8A1F, 0xFFFFB020 };

    private Run() {}

    static long now() {
        return System.currentTimeMillis();
    }

    static synchronized JSONObject load(Context c) {
        String s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null);
        if (s == null) return null;
        try {
            return new JSONObject(s);
        } catch (JSONException e) {
            return null;
        }
    }

    static synchronized void save(Context c, JSONObject r) {
        if (r == null) c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).commit();
        else c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, r.toString()).commit();
    }

    static String curId(JSONObject r) {
        return r == null || r.isNull("cur") ? null : r.optString("cur", null);
    }

    static boolean isDone(JSONObject r, String id) {
        JSONArray d = r.optJSONArray("done");
        if (d == null) return false;
        for (int i = 0; i < d.length(); i++) if (id.equals(d.optString(i))) return true;
        return false;
    }

    static JSONObject cur(JSONObject r) {
        String id = curId(r);
        if (id == null) return null;
        JSONArray q = r.optJSONArray("q");
        if (q == null) return null;
        for (int i = 0; i < q.length(); i++) {
            JSONObject t = q.optJSONObject(i);
            if (t != null && id.equals(t.optString("id"))) return t;
        }
        return null;
    }

    static JSONObject next(JSONObject r) {
        if (r == null) return null;
        String id = curId(r);
        JSONArray q = r.optJSONArray("q");
        if (q == null) return null;
        for (int i = 0; i < q.length(); i++) {
            JSONObject t = q.optJSONObject(i);
            if (t == null) continue;
            String tid = t.optString("id");
            if (!tid.equals(id) && !isDone(r, tid)) return t;
        }
        return null;
    }

    static int color(JSONObject t) {
        String hex = t == null ? "" : t.optString("col", "");
        if (hex.startsWith("#")) {
            try {
                return Color.parseColor(hex);
            } catch (IllegalArgumentException ignored) {
                // fall back to the built-in palette
            }
        }
        int i = t == null ? 0 : t.optInt("c", 0);
        return COL[((i % COL.length) + COL.length) % COL.length];
    }

    private static void advance(JSONObject r, long t) throws JSONException {
        JSONObject c = cur(r);
        long a = r.optLong("prev") + r.optLong("acc") + ("run".equals(r.optString("ph")) ? t - r.optLong("seg") : 0);
        JSONObject l = new JSONObject();
        l.put("re", r.optInt("restarts", 0));
        r.put("prev", 0);
        r.put("restarts", 0);
        r.put("over", false);
        r.put("base", 0);
        l.put("id", c != null ? c.optString("id") : "");
        l.put("name", c != null ? c.optString("name") : "");
        l.put("plan", c != null ? c.optLong("sec") : 0);
        l.put("act", Math.round(a / 1000.0));
        l.put("c", c != null ? c.optInt("c", 0) : 0);
        if (c != null && c.has("col")) l.put("col", c.optString("col"));
        r.getJSONArray("log").put(l);
        String id = curId(r);
        if (id != null) r.getJSONArray("done").put(id);
        JSONObject n = next(r);
        if (n != null) {
            long len = n.optLong("sec") * 1000L;
            r.put("cur", n.getString("id"));
            r.put("ph", "run");
            r.put("end", t + len);
            r.put("seg", t);
            r.put("acc", 0);
            r.put("len", len);
            r.put("ring", 0);
        } else {
            r.put("cur", JSONObject.NULL);
            r.put("ph", "done");
            r.put("t1", t);
        }
    }

    /** Applies one action and saves. queue is used by start and queue; sec by extend. */
    static JSONObject act(Context ctx, String a, JSONArray queue, long sec) throws JSONException {
        return act(ctx, a, queue, sec, null);
    }

    static synchronized JSONObject act(Context ctx, String a, JSONArray queue, long sec, String taskId) throws JSONException {
        JSONObject r = load(ctx);
        long t = now();
        if ("start".equals(a)) {
            if (queue == null || queue.length() == 0) return r;
            JSONObject first = queue.getJSONObject(0);
            long len = first.optLong("sec") * 1000L;
            r = new JSONObject();
            r.put("q", queue);
            r.put("cur", first.getString("id"));
            r.put("ph", "run");
            r.put("end", t + len);
            r.put("seg", t);
            r.put("acc", 0);
            r.put("left", 0);
            r.put("len", len);
            r.put("ring", 0);
            r.put("over", false);
            r.put("base", 0);
            r.put("done", new JSONArray());
            r.put("log", new JSONArray());
            r.put("t0", t);
            r.put("t1", 0);
        } else if (r == null) {
            return null;
        } else {
            String ph = r.optString("ph");
            long ms = sec * 1000L;
            switch (a) {
                case "pause":
                    if ("run".equals(ph)) {
                        r.put("left", r.optLong("end") - t);
                        r.put("acc", r.optLong("acc") + t - r.optLong("seg"));
                        r.put("ph", "pause");
                    }
                    break;
                case "resume":
                    if ("pause".equals(ph)) {
                        r.put("end", t + r.optLong("left"));
                        r.put("seg", t);
                        r.put("ph", "run");
                    }
                    break;
                case "extend":
                    if ("run".equals(ph)) {
                        r.put("end", r.optLong("end") + ms);
                        r.put("len", r.optLong("len") + ms);
                    } else if ("pause".equals(ph)) {
                        r.put("left", r.optLong("left") + ms);
                        r.put("len", r.optLong("len") + ms);
                    } else if ("ring".equals(ph)) {
                        r.put("end", t + ms);
                        r.put("seg", t);
                        r.put("len", r.optLong("acc") + ms);
                        r.put("ph", "run");
                    }
                    break;
                case "next":
                    if (!"done".equals(ph)) advance(r, t);
                    break;
                case "hold":
                    if (!"done".equals(ph)) {
                        advance(r, t);
                        if ("run".equals(r.optString("ph"))) {
                            r.put("left", r.optLong("len"));
                            r.put("acc", 0);
                            r.put("ph", "pause");
                        }
                    }
                    break;
                case "keep":
                    // still going: count on from the moment it rang and ask again later
                    if ("ring".equals(ph)) {
                        if (!r.optBoolean("over")) {
                            r.put("base", r.optLong("acc"));
                            r.put("over", true);
                        }
                        r.put("ph", "run");
                        r.put("seg", r.optLong("ring"));
                        r.put("end", t + CHECK_MS);
                    }
                    break;
                case "undone":
                    if (taskId != null) {
                        JSONArray d = r.optJSONArray("done"), nd = new JSONArray();
                        if (d != null) for (int i = 0; i < d.length(); i++) if (!taskId.equals(d.optString(i))) nd.put(d.optString(i));
                        r.put("done", nd);
                    }
                    break;
                case "redo":
                    if (!"done".equals(ph)) {
                        r.put("prev", r.optLong("prev") + r.optLong("acc") + ("run".equals(ph) ? t - r.optLong("seg") : 0));
                        r.put("restarts", r.optInt("restarts", 0) + 1);
                        r.put("over", false);
                        r.put("base", 0);
                        JSONObject c = cur(r);
                        long len = (c != null ? c.optLong("sec") : 0) * 1000L;
                        r.put("ph", "run");
                        r.put("end", t + len);
                        r.put("seg", t);
                        r.put("acc", 0);
                        r.put("len", len);
                        r.put("ring", 0);
                    }
                    break;
                case "stop":
                    r = null;
                    break;
                case "queue":
                    if (!"done".equals(ph) && queue != null) {
                        String id = curId(r);
                        boolean has = false;
                        for (int i = 0; i < queue.length(); i++) {
                            JSONObject q = queue.optJSONObject(i);
                            if (q != null && q.optString("id").equals(id)) has = true;
                        }
                        if (!has) {
                            JSONObject c = cur(r);
                            JSONArray nq = new JSONArray();
                            if (c != null) nq.put(c);
                            for (int i = 0; i < queue.length(); i++) nq.put(queue.get(i));
                            queue = nq;
                        }
                        r.put("q", queue);
                    }
                    break;
                default:
                    break;
            }
        }
        // ring when the time is up; an alarm may arrive a moment early, so "check" allows two seconds
        if (r != null && "run".equals(r.optString("ph")) && t >= r.optLong("end") - ("check".equals(a) ? 2000 : 0)) {
            r.put("acc", r.optLong("acc") + r.optLong("end") - r.optLong("seg"));
            r.put("ring", r.optLong("end"));
            r.put("ph", "ring");
        }
        save(ctx, r);
        return r;
    }

    /* ---------- alarms and notifications ---------- */

    static PendingIntent alarmPi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction("com.cherryyux.next.ALARM");
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent openPi(Context c, boolean ring) {
        Intent i = new Intent(c, MainActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("ring", ring);
        return PendingIntent.getActivity(c, ring ? 2 : 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent action(Context c, String a) {
        Intent i = new Intent(c, ActionReceiver.class).setAction("com.cherryyux.next.act." + a);
        return PendingIntent.getBroadcast(c, 10 + a.hashCode() % 1000, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    static void schedule(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = alarmPi(c);
        try {
            if (canExact(c)) {
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, openPi(c, false)), pi);
                return;
            }
        } catch (SecurityException ignored) {
            // fall through to an inexact alarm
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    static void unschedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarmPi(c));
    }

    static Uri alarmSound() {
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        return u;
    }

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CH_RUN) == null) {
            NotificationChannel ch = new NotificationChannel(CH_RUN, "Countdown", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("The current task and its time left");
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_RING) == null) {
            NotificationChannel ch = new NotificationChannel(CH_RING, "Time's up alarm", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Rings when a task's time is up");
            ch.setSound(alarmSound(), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build());
            ch.enableVibration(true);
            ch.setVibrationPattern(VIBE);
            ch.setBypassDnd(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33
            || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static void post(Context c, int id, Notification n) {
        if (!canNotify(c)) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(id, n);
    }

    static void cancel(Context c, int id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id);
    }

    /** Makes alarms and notifications match the saved state. */
    static void sync(Context c, JSONObject r) {
        sync(c, r, true);
    }

    static boolean stale(JSONObject r) {
        return r != null && "ring".equals(r.optString("ph")) && now() - r.optLong("ring") > STALE_MS;
    }

    /** alert=false keeps an alarm that is already showing from starting over (the app just opened). */
    static void sync(Context c, JSONObject r, boolean alert) {
        channels(c);
        String ph = r == null ? "" : r.optString("ph");
        if ("run".equals(ph)) schedule(c, r.optLong("end"));
        else unschedule(c);
        if (!"ring".equals(ph) || stale(r)) cancel(c, N_RING);
        if ("run".equals(ph) || "pause".equals(ph)) post(c, N_RUN, runNote(c, r));
        else cancel(c, N_RUN);
        if ("ring".equals(ph) && alert && !stale(r)) post(c, N_RING, ringNote(c, r));
        if (!"done".equals(ph)) cancel(c, N_DONE);
    }

    static String dur(long s) {
        if (s < 60) return s + " s";
        long h = s / 3600, m = (s % 3600) / 60, r = s % 60;
        if (h > 0) return h + " h" + (m > 0 ? " " + m : "");
        return m + " min" + (r > 0 ? " " + r + " s" : "");
    }

    static String hhmm(long t) {
        Calendar k = Calendar.getInstance();
        k.setTimeInMillis(t);
        return String.format(Locale.ROOT, "%02d:%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE));
    }

    static String clock(long ms) {
        long s = Math.max(0, (ms + 999) / 1000), h = s / 3600, m = (s % 3600) / 60, r = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, r) : String.format(Locale.ROOT, "%d:%02d", m, r);
    }

    static Notification runNote(Context c, JSONObject r) {
        JSONObject cur = cur(r), n = next(r);
        boolean running = "run".equals(r.optString("ph"));
        boolean ready = !running && r.optLong("acc") == 0 && r.optLong("left") == r.optLong("len");
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_RUN)
            .setSmallIcon(R.drawable.ic_stat_next)
            .setContentTitle(cur != null ? cur.optString("name") : "Next")
            .setContentText(n != null ? "Up next: " + n.optString("name") + ", " + dur(n.optLong("sec")) : "Last task")
            .setColor(color(cur))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPi(c, false));
        boolean over = r.optBoolean("over");
        long extra = Math.max(0, r.optLong("acc") + (running ? now() - r.optLong("seg") : 0) - r.optLong("base"));
        if (over && running) {
            long end = r.optLong("end");
            b.setWhen(now() - extra).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(false)
                .setSubText("extra time, asks again at " + hhmm(end))
                .addAction(0, "Pause", action(c, "pause"))
                .addAction(0, n != null ? "Done" : "Finish", action(c, "next"))
                .addAction(0, "Stop", action(c, "stop"));
        } else if (over) {
            b.setShowWhen(false)
                .setSubText("Paused, +" + clock(extra) + " extra")
                .addAction(0, "Resume", action(c, "resume"))
                .addAction(0, n != null ? "Done" : "Finish", action(c, "next"))
                .addAction(0, "Stop", action(c, "stop"));
        } else if (running) {
            long end = r.optLong("end");
            b.setWhen(end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setSubText("ends at " + hhmm(end))
                .addAction(0, "Pause", action(c, "pause"))
                .addAction(0, "+5 min", action(c, "extend"))
                .addAction(0, n != null ? "Next" : "Finish", action(c, "next"));
        } else {
            b.setShowWhen(false)
                .setSubText(ready ? "Ready" : "Paused, " + clock(r.optLong("left")) + " left")
                .addAction(0, ready ? "Start" : "Resume", action(c, "resume"))
                .addAction(0, n != null ? "Next" : "Finish", action(c, "next"))
                .addAction(0, "Stop", action(c, "stop"));
        }
        return b.build();
    }

    static Notification ringNote(Context c, JSONObject r) {
        JSONObject cur = cur(r), n = next(r);
        boolean over = r.optBoolean("over");
        PendingIntent full = openPi(c, true);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_RING)
            .setSmallIcon(R.drawable.ic_stat_next)
            .setContentTitle((over ? "Still going? " : "Time's up: ") + (cur != null ? cur.optString("name") : ""))
            .setContentText(over ? dur(Math.max(0, r.optLong("acc") - r.optLong("base")) / 1000) + " extra so far"
                : "Done, or still going?")
            .setColor(color(cur))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(10 * 60 * 1000L)
            .setSound(alarmSound(), AudioManager.STREAM_ALARM)
            .setVibrate(VIBE);
        b.addAction(0, "Still going", action(c, "keep"));
        b.addAction(0, n != null ? "Done, start " + n.optString("name") : "Done, finish", action(c, "next"));
        if (n != null) b.addAction(0, "Done, wait", action(c, "hold"));
        else if (!over) b.addAction(0, "+5 min", action(c, "extend"));
        Notification x = b.build();
        x.flags |= Notification.FLAG_INSISTENT;
        return x;
    }

    static void doneNote(Context c, JSONObject r) {
        JSONArray log = r.optJSONArray("log");
        int count = log == null ? 0 : log.length();
        long act = 0;
        for (int i = 0; i < count; i++) act += log.optJSONObject(i).optLong("act");
        Notification n = new NotificationCompat.Builder(c, CH_RUN)
            .setSmallIcon(R.drawable.ic_stat_next)
            .setContentTitle("All done")
            .setContentText(count + (count == 1 ? " task in " : " tasks in ") + dur(act))
            .setColor(COL[0])
            .setAutoCancel(true)
            .setContentIntent(openPi(c, false))
            .build();
        post(c, N_DONE, n);
    }
}
