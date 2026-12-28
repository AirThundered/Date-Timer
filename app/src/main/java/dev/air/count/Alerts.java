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

    static final String WEEK = "dev.air.count.WEEK";
    static final String HOUR = "dev.air.count.HOUR";

    static void schedule(Context c, Event e, int id) {
        long end = e.target(System.currentTimeMillis());
        set(c, id, FINISH, e.notify, end);
        set(c, id, REMIND, e.remind, end - Countdown.DAY);
        set(c, id, WEEK, e.remindWeek, end - 7 * Countdown.DAY);
        set(c, id, HOUR, e.remindHour, end - 3_600_000L);
        pinned(c, e, id, end);
    }

    static void cancel(Context c, int id) {
        for (String action : new String[]{FINISH, REMIND, WEEK, HOUR}) set(c, id, action, false, 0);
        c.getSystemService(NotificationManager.class).cancel(id * 8 + 4);
    }

    static boolean ours(String action) {
        return FINISH.equals(action) || REMIND.equals(action) || WEEK.equals(action) || HOUR.equals(action);
    }

    /** A silent notification with a running countdown that stays in the shade. */
    private static void pinned(Context c, Event e, int id, long end) {
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        long now = System.currentTimeMillis();
        if (!e.pinned || end <= now || !allowed(c)) {
            manager.cancel(id * 8 + 4);
            return;
        }
        manager.createNotificationChannel(
                new NotificationChannel("pinned", "Отсчёт в шторке", NotificationManager.IMPORTANCE_LOW));
        int days = (int) ((end - now) / Countdown.DAY);
        manager.notify(id * 8 + 4, new Notification.Builder(c, "pinned")
                .setSmallIcon(R.drawable.notify)
                .setContentTitle(e.name)
                .setContentText(days > 0 ? "Ещё " + days + " " + Countdown.plural(days, "день", "дня", "дней")
                        : "Меньше суток")
                .setWhen(end)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE))
                .build());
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
        String action = i.getAction();
        String text = finish ? (e.finishText.isEmpty() ? "Дождались! 🎉" : e.finishText)
                : WEEK.equals(action) ? "Осталась неделя" : HOUR.equals(action) ? "Остался час" : "Остались сутки";

        NotificationManager manager = c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel("events", "События", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        manager.notify(id * 8 + (finish ? 0 : WEEK.equals(action) ? 2 : HOUR.equals(action) ? 3 : 1), new Notification.Builder(c, "events")
                .setSmallIcon(R.drawable.notify)
                .setContentTitle(e.name)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
