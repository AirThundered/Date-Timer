package dev.air.count;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.util.TimeZone;

public class Widget extends AppWidgetProvider {
    private static final String ACTION = "dev.air.count.ROLLOVER";

    static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, Widget.class));
    }

    /** Builds the widget picture. The settings screen uses the same method for its preview. */
    static RemoteViews views(Context c, Event e, int id, int widthDp, int heightDp) {
        long now = System.currentTimeMillis();
        boolean compact = heightDp < 100;
        RemoteViews v = new RemoteViews(c.getPackageName(), compact ? R.layout.widget_compact : R.layout.widget);
        boolean arrived = e.arrived(now);
        int color = Theme.textColor(e);

        float density = c.getResources().getDisplayMetrics().density;
        float pixels = Math.min(density, 640f / Math.max(widthDp, heightDp));
        float bar = e.progress && !compact && !arrived ? e.fraction(now) : -1f;
        v.setImageViewBitmap(R.id.art, Theme.art(c, e, id,
                Math.max(1, Math.round(widthDp * pixels)), Math.max(1, Math.round(heightDp * pixels)),
                22 * pixels, bar));

        for (int view : new int[]{R.id.name, R.id.months, R.id.months_label, R.id.days, R.id.days_label,
                R.id.clock, R.id.date}) {
            v.setTextColor(view, color);
        }
        v.setTextViewText(R.id.name, e.name);

        float scale = compact ? Math.max(0.75f, Math.min(1f, widthDp / 220f))
                : Math.max(0.7f, Math.min(1.5f, Math.min(widthDp / 250f, heightDp / 150f)));
        size(v, R.id.name, (compact ? 12 : 16) * scale);
        size(v, R.id.months, (compact ? 18 : 34) * scale);
        size(v, R.id.days, (compact ? 18 : 34) * scale);
        size(v, R.id.months_label, (compact ? 10 : 11) * scale);
        size(v, R.id.days_label, (compact ? 10 : 11) * scale);
        size(v, R.id.clock, (compact ? 18 : 26) * scale);
        size(v, R.id.date, 11 * scale);

        if (arrived) {
            v.setViewVisibility(R.id.numbers, View.GONE);
            v.setViewVisibility(R.id.clock, View.GONE);
            v.setViewVisibility(R.id.date, View.VISIBLE);
            v.setTextViewText(R.id.date, "Дождались! 🎉");
            size(v, R.id.date, (compact ? 16 : 24) * scale);
            return v;
        }

        long end = e.target(now);
        Countdown left = Countdown.between(now, end, e.months, TimeZone.getDefault());
        number(v, R.id.months_box, R.id.months, R.id.months_label, left.months,
                Countdown.plural(left.months, "месяц", "месяца", "месяцев"));
        number(v, R.id.days_box, R.id.days, R.id.days_label, left.days,
                Countdown.plural(left.days, "день", "дня", "дней"));
        v.setViewVisibility(R.id.numbers, left.months + left.days > 0 ? View.VISIBLE : View.GONE);

        // A tiny one-row widget has no room for both.
        boolean onlyNumbers = compact && widthDp < 180 && left.months + left.days > 0;
        v.setViewVisibility(R.id.clock, onlyNumbers ? View.GONE : View.VISIBLE);
        v.setChronometerCountDown(R.id.clock, true);
        v.setChronometer(R.id.clock, SystemClock.elapsedRealtime() + left.boundary - now, null, true);

        boolean dateLine = e.showDate && !compact && heightDp >= 130;
        v.setViewVisibility(R.id.date, dateLine ? View.VISIBLE : View.GONE);
        if (dateLine) v.setTextViewText(R.id.date, DateFormat.format("d MMMM yyyy, HH:mm", end));
        return v;
    }

    private static void number(RemoteViews v, int box, int value, int label, int n, String word) {
        v.setViewVisibility(box, n > 0 ? View.VISIBLE : View.GONE);
        v.setTextViewText(value, String.valueOf(n));
        v.setTextViewText(label, word);
    }

    private static void size(RemoteViews v, int view, float sp) {
        // Dp on purpose: the widget cell does not grow with the system font size.
        v.setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_DIP, sp);
    }

    static void update(Context c, int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        Event e = Event.load(c, id);
        Bundle options = manager.getAppWidgetOptions(id);
        // Launchers report portrait as min width x max height, landscape as max width x min height.
        boolean landscape = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int width = options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int height = options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        RemoteViews v = views(c, e, id, width > 0 ? width : 250, height > 0 ? height : 120);

        Intent edit = new Intent(c, Settings.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(Uri.parse("timer://widget/" + id));
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, id, edit,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, v);
        schedule(c, e, id);
    }

    private static PendingIntent alarm(Context c, int id, int flags) {
        Intent i = new Intent(c, Widget.class).setAction(ACTION).setData(Uri.parse("timer://alarm/" + id));
        return PendingIntent.getBroadcast(c, id, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, Event e, int id) {
        long now = System.currentTimeMillis();
        TimeZone zone = TimeZone.getDefault();
        long next;
        if (e.arrived(now)) {
            if (!e.yearly) return;
            next = Countdown.nextMidnight(now, zone);
        } else {
            next = Countdown.between(now, e.target(now), e.months, zone).boundary;
        }
        next = Math.max(next, now) + 20;

        AlarmManager alarms = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending = alarm(c, id, PendingIntent.FLAG_UPDATE_CURRENT);
        // Not a wake-up alarm: a sleeping phone shows no widgets, and it fires as soon as it wakes.
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC, next, pending);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC, next, pending);
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, id);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (ACTION.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            for (int id : ids(c)) update(c, id);
        }
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        for (int id : ids) {
            Event.prefs(c, id).edit().clear().apply();
            Event.photo(c, id).delete();
            PendingIntent pending = alarm(c, id, PendingIntent.FLAG_NO_CREATE);
            if (pending != null) {
                ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pending);
                pending.cancel();
            }
        }
    }
}
