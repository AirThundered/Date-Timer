package dev.air.count;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

/** Notifications at the moment of an event and a day before it. */
final class Alerts {
    static final String FINISH = "dev.air.count.FINISH";
    static final String REMIND = "dev.air.count.REMIND";

    static void schedule(Context c, Event e, int id) {
        long end = e.target(System.currentTimeMillis());
        set(c, id, FINISH, e.notify, end);
        set(c, id, REMIND, e.remind, end - Countdown.DAY);
    }

    static void cancel(Context c, int id) {
        set(c, id, FINISH, false, 0);
        set(c, id, REMIND, false, 0);
    }

    private static void set(Context c, int id, String action, boolean wanted, long at) {
        Intent i = new Intent(c, Widget.class).setAction(action)
                .setData(Uri.parse("timer://" + action + "/" + id))
                .putExtra("id", id).putExtra("at", at);
        AlarmManager alarms = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (!wanted) {
            PendingIntent old = PendingIntent.getBroadcast(c, id, i,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (old != null) {
                alarms.cancel(old);
                old.cancel();
            }
            return;
        }
        // A moment in the past is left alone: its alarm may be about to be delivered.
        if (at <= System.currentTimeMillis()) return;
        PendingIntent pending = PendingIntent.getBroadcast(c, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        }
    }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static void show(Context c, Intent i) {
        int id = i.getIntExtra("id", 0);
        // Too late to be useful, for example after the clock was moved far ahead.
        if (System.currentTimeMillis() - i.getLongExtra("at", 0) > Countdown.DAY / 2 || !allowed(c)) return;
        if (Event.prefs(c, id).getAll().isEmpty()) return;
        Event e = Event.load(c, id);
        boolean finish = FINISH.equals(i.getAction());
        String text = finish ? (e.finishText.isEmpty() ? "Дождались! 🎉" : e.finishText) : "Остались сутки";

        NotificationManager manager = c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel("events", "События", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        manager.notify(id * 2 + (finish ? 0 : 1), new Notification.Builder(c, "events")
                .setSmallIcon(R.drawable.notify)
                .setContentTitle(e.name)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
