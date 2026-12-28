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
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        if (e.daily) {
            e = Event.fromBundle(e.toBundle()); // a copy, so the saved choice is not touched
            e.theme = Theme.ofTheDay(now, id);
        }
        boolean up = e.countingUp(now);
        boolean arrived = !up && e.arrived(now);
        int color = Theme.textColor(e);
        float density = c.getResources().getDisplayMetrics().density;

        // Where the text goes: the whole widget, or one side of a wide one.
        int align = e.align;
        if (align == Event.AUTO) align = Theme.hasSubject(e.theme) ? Event.LEFT : Event.CENTER;
        if (widthDp < heightDp * 1.5f) align = Event.CENTER;
        int free = align == Event.CENTER ? 0 : Math.round(widthDp * 0.36f);
        int textWidth = widthDp - free;
        float textCenter = (align == Event.RIGHT ? free + textWidth / 2f : textWidth / 2f) / widthDp;
        int side = compact ? 8 : 10;
        v.setViewPadding(R.id.body,
                Math.round((side + (align == Event.RIGHT ? free : 0)) * density),
                Math.round((compact ? 0 : 10) * density),
                Math.round((side + (align == Event.LEFT ? free : 0)) * density),
                Math.round((compact ? 0 : 14) * density));

        float pixels = Math.min(density, 640f / Math.max(widthDp, heightDp));
        float bar = e.progress && !compact && !arrived && !up ? e.fraction(now) : -1f;
        v.setImageViewBitmap(R.id.art, Theme.art(c, e, id,
                Math.max(1, Math.round(widthDp * pixels)), Math.max(1, Math.round(heightDp * pixels)),
                22 * pixels, bar, textCenter));

        for (int view : new int[]{R.id.name, R.id.months, R.id.months_label, R.id.days, R.id.days_label,
                R.id.clock, R.id.date}) {
            v.setTextColor(view, color);
        }
        if (compact) v.setTextColor(R.id.clock_below, color);
        v.setTextViewText(R.id.name, e.name);
        // Each number sits on its own tile, so that "1" month and "2" days never read as "12".
        int tile = !e.tiles ? 0 : Theme.isLight(color) ? R.drawable.tile_dark : R.drawable.tile_light;
        v.setInt(R.id.months_box, "setBackgroundResource", tile);
        v.setInt(R.id.days_box, "setBackgroundResource", tile);

        // Info under the clock, most important first, in a long and a short wording.
        List<String> full = new ArrayList<>(), brief = new ArrayList<>();
        if (up) {
            add(full, brief, "прошло с " + DateFormat.format("d MMMM yyyy", e.date),
                    "с " + DateFormat.format("dd.MM.yy", e.date));
        } else if (!arrived) {
            long end = e.target(now);
            if (e.showDate) {
                add(full, brief, DateFormat.format("d MMMM yyyy, HH:mm", end).toString(),
                        DateFormat.format("d MMM, HH:mm", end).toString());
            }
            int age = e.years(now);
            if (age > 0) {
                String years = age + " " + Countdown.plural(age, "год", "года", "лет");
                add(full, brief, "исполнится " + years, years);
            }
            if (e.info == Event.NIGHTS) {
                int n = Countdown.nights(now, end, TimeZone.getDefault());
                String word = n + " " + Countdown.plural(n, "сон", "сна", "снов");
                add(full, brief, word, word);
            } else if (e.info == Event.WEEKENDS) {
                int n = Countdown.weekendDays(now, end, TimeZone.getDefault());
                add(full, brief, n + " " + Countdown.plural(n, "выходной", "выходных", "выходных"), n + " вых.");
            }
            if (e.percent) {
                int percent = (int) (e.fraction(now) * 100);
                add(full, brief, "пройдено " + percent + "%", percent + "%");
            }
        }

        String[] items = full.toArray(new String[0]), briefs = brief.toArray(new String[0]);
        float wanted = e.textScale / 100f;
        float scale;
        String info;
        if (compact) {
            scale = wanted * Math.max(0.75f, Math.min(1f, textWidth / 220f));
            // One line at most, and only when the row above leaves room for it.
            List<String> line = Fit.pack(briefs, Fit.characters(textWidth - 2 * side, scale));
            info = heightDp >= 64 && !line.isEmpty() ? line.get(0) : "";
        } else {
            long hours = arrived || up ? 0 : Math.max(0, e.target(now) - now) / 3_600_000L;
            boolean numbers = e.units != Event.HOURS || up || hours == 0;
            float base = Math.max(0.6f, Math.min(1.6f, textWidth / 200f));
            // Vertical padding takes 24dp.
            Fit fit = Fit.of(items, briefs, base * wanted, textWidth - 2 * side, heightDp - 24,
                    numbers, e.units == Event.HOURS && !up ? 45 : 31);
            scale = fit.scale;
            info = fit.text;
        }
        v.setViewVisibility(R.id.date, info.isEmpty() ? View.GONE : View.VISIBLE);
        v.setTextViewText(R.id.date, info);
        size(v, R.id.name, (compact ? 12 : 16) * scale);
        size(v, R.id.months, (compact ? 18 : 30) * scale);
        size(v, R.id.days, (compact ? 18 : 30) * scale);
        size(v, R.id.months_label, (compact ? 10 : 11) * scale);
        size(v, R.id.days_label, (compact ? 10 : 11) * scale);
        size(v, R.id.date, 11 * scale);

        if (arrived) {
            v.setViewVisibility(R.id.numbers, View.GONE);
            v.setViewVisibility(R.id.clock, View.GONE);
            v.setViewVisibility(R.id.date, View.VISIBLE);
            String done = e.finishText.isEmpty() ? "Дождались! 🎉" : e.finishText;
            int age = e.years(now);
            if (age > 0) done += "\n" + age + " " + Countdown.plural(age, "год", "года", "лет");
            v.setTextViewText(R.id.date, done);
            size(v, R.id.date, (compact ? 16 : 24) * scale);
            return v;
        }

        if (up) {
            long passed = now - e.date;
            int total = (int) (passed / Countdown.DAY);
            number(v, R.id.months_box, R.id.months, R.id.months_label, 0, "");
            number(v, R.id.days_box, R.id.days, R.id.days_label, total,
                    Countdown.plural(total, "день", "дня", "дней"));
            v.setViewVisibility(R.id.numbers, total > 0 ? View.VISIBLE : View.GONE);
            int clockId = R.id.clock;
            if (compact) {
                clockId = arrange(v, new int[]{0, total},
                        new String[]{"", Countdown.plural(total, "день", "дня", "дней")}, new String[]{"", "дн"},
                        8, scale, textWidth - 2 * side, heightDp);
            } else {
                size(v, R.id.clock, 26 * scale);
                v.setViewVisibility(R.id.clock, View.VISIBLE);
            }
            v.setChronometerCountDown(clockId, false);
            v.setChronometer(clockId, SystemClock.elapsedRealtime() - passed % Countdown.DAY, null, true);
            return v;
        }

        long end = e.target(now);
        Countdown left = e.units == Event.HOURS ? Countdown.hoursOnly(end)
                : Countdown.between(now, end, e.units == Event.MONTHS, TimeZone.getDefault());
        boolean weeks = e.units == Event.WEEKS;
        int big = weeks ? left.days / 7 : left.months;
        int days = weeks ? left.days % 7 : left.days;
        number(v, R.id.months_box, R.id.months, R.id.months_label, big, weeks
                ? Countdown.plural(big, "неделя", "недели", "недель")
                : Countdown.plural(big, "месяц", "месяца", "месяцев"));
        number(v, R.id.days_box, R.id.days, R.id.days_label, days,
                Countdown.plural(days, "день", "дня", "дней"));
        v.setViewVisibility(R.id.numbers, left.months + left.days > 0 ? View.VISIBLE : View.GONE);

        long hours = Math.max(0, left.boundary - now) / 3_600_000L;
        int characters = 6 + String.valueOf(hours).length();
        int clockId = R.id.clock;
        if (compact) {
            String bigShort = weeks ? "нед" : "мес";
            clockId = arrange(v, new int[]{big, days},
                    new String[]{weeks ? Countdown.plural(big, "неделя", "недели", "недель")
                            : Countdown.plural(big, "месяц", "месяца", "месяцев"),
                            Countdown.plural(days, "день", "дня", "дней")},
                    new String[]{bigShort, "дн"}, characters, scale, textWidth - 2 * side, heightDp);
        } else {
            // Hours-only clocks can be long ("1234:56:07"), so never let them outgrow the widget.
            float clock = (e.units == Event.HOURS ? 38 : 26) * scale;
            size(v, R.id.clock, Math.min(clock, (textWidth - 2 * side) / (characters * 0.6f)));
            v.setViewVisibility(R.id.clock, View.VISIBLE);
        }
        v.setChronometerCountDown(clockId, true);
        // Chronometer drops the unfinished second; +999 rounds up, so zero never shows too early.
        v.setChronometer(clockId, SystemClock.elapsedRealtime() + left.boundary - now + 999, null, true);

        return v;
    }

    /** Lays out the one-row widget so that nothing is cut off; returns the clock view to use. */
    private static int arrange(RemoteViews v, int[] numbers, String[] words, String[] shortWords,
                               int characters, float scale, int width, int heightDp) {
        Fit.Row row = Fit.row(numbers, words, shortWords, characters, scale, width, heightDp);
        String[] used = row.shortWords ? shortWords : words;
        v.setTextViewText(R.id.months_label, used[0]);
        v.setTextViewText(R.id.days_label, used[1]);
        size(v, R.id.months, 18 * row.scale);
        size(v, R.id.days, 18 * row.scale);
        size(v, R.id.months_label, 10 * row.scale);
        size(v, R.id.days_label, 10 * row.scale);
        int clock = row.clockBelow ? R.id.clock_below : R.id.clock;
        size(v, clock, 18 * row.scale);
        v.setViewVisibility(R.id.clock, row.clock && !row.clockBelow ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.clock_below, row.clockBelow ? View.VISIBLE : View.GONE);
        // With the clock underneath there may be no room left for the info line.
        if (row.clockBelow && heightDp < 76 * row.scale) v.setViewVisibility(R.id.date, View.GONE);
        return clock;
    }

    private static void add(List<String> full, List<String> brief, String longer, String shorter) {
        full.add(longer);
        brief.add(shorter);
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

    /** The size the widget has right now, {width, height} in dp. */
    static int[] size(Context c, int id) {
        Bundle options = AppWidgetManager.getInstance(c).getAppWidgetOptions(id);
        // Launchers report portrait as min width x max height, landscape as max width x min height.
        boolean landscape = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int width = options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int height = options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        return new int[]{width > 0 ? width : 250, height > 0 ? height : 120};
    }

    private static RemoteViews clickable(Context c, Event e, int id, int width, int height) {
        RemoteViews v = views(c, e, id, width, height);
        Intent edit = e.tapPrecise
                ? new Intent(c, PreciseActivity.class).putExtras(e.toBundle())
                : new Intent(c, Settings.class);
        edit.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(Uri.parse("timer://" + (e.tapPrecise ? "precise/" : "widget/") + id));
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, id, edit,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    @SuppressWarnings("deprecation")
    static void update(Context c, int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        Event e = Event.load(c, id);
        RemoteViews v = null;
        if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+ tells the exact sizes, so each gets its own picture and layout.
            ArrayList<SizeF> sizes = manager.getAppWidgetOptions(id)
                    .getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            if (sizes != null && !sizes.isEmpty()) {
                Map<SizeF, RemoteViews> bySize = new HashMap<>();
                for (SizeF s : sizes.subList(0, Math.min(4, sizes.size()))) {
                    bySize.put(s, clickable(c, e, id, Math.round(s.getWidth()), Math.round(s.getHeight())));
                }
                v = new RemoteViews(bySize);
            }
        }
        if (v == null) {
            int[] s = size(c, id);
            v = clickable(c, e, id, s[0], s[1]);
        }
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
        Alerts.schedule(c, e, id);
        long next;
        long delay = 20;
        if (e.countingUp(now)) {
            next = e.date + ((now - e.date) / Countdown.DAY + 1) * Countdown.DAY;
        } else if (e.arrived(now)) {
            // A passed one-off only needs waking again to change the background.
            if (!e.yearly && !e.daily && e.info == Event.NO_INFO) return;
            next = Countdown.nextMidnight(now, zone);
        } else {
            long end = e.target(now);
            next = e.units == Event.HOURS ? end
                    : Countdown.between(now, end, e.units == Event.MONTHS, zone).boundary;
            // Between two days, let "00:00" stay for its second before the next day starts.
            if (next < end) delay = 990;
        }
        if (e.daily || e.info != Event.NO_INFO) next = Math.min(next, Countdown.nextMidnight(now, zone));
        next = Math.max(next + delay, now + 20);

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
        if (Alerts.ours(a)) {
            Alerts.show(c, i);
            return;
        }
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
            Alerts.cancel(c, id);
            PendingIntent pending = alarm(c, id, PendingIntent.FLAG_NO_CREATE);
            if (pending != null) {
                ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pending);
                pending.cancel();
            }
        }
    }
}
