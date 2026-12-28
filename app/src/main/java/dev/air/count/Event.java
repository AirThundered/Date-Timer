package dev.air.count;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.io.File;
import java.util.Calendar;
import java.util.TimeZone;

/** Settings of one widget. */
final class Event {
    String name = "Новый год";
    long date = newYear();
    boolean yearly = true;
    /** How often a repeating event comes back (Countdown.YEAR, MONTH or WEEK); "yearly" means "repeats". */
    int period = Countdown.YEAR;
    static final int MONTHS = 0, DAYS = 1, HOURS = 2, WEEKS = 3;
    static final int AUTO = 0, LEFT = 1, CENTER = 2, RIGHT = 3;

    int units = MONTHS;
    /** Text size in percent. */
    int textScale = 100;
    /** Extra darkening of the background in percent. */
    int dim = 0;
    int align = AUTO;
    /** Which part of an own photo stays visible, 0..100. */
    int focusX = 50, focusY = 50;
    String finishText = "";
    boolean notify, remind, countUp, percent, daily, tapPrecise;
    boolean tiles = true;
    boolean pinned, remindWeek, remindHour, anniversary;
    static final int NO_INFO = 0, NIGHTS = 1, WEEKENDS = 2;
    int info = NO_INFO;
    boolean progress = true;
    boolean showDate = true;
    int theme = Theme.NEW_YEAR;
    int background = 0xff17233b;
    /** 0 means the colour that belongs to the theme. */
    int textColor = 0;
    long created = System.currentTimeMillis();
    /** A newly picked photo that has not been saved yet. */
    File pendingPhoto;

    static SharedPreferences prefs(Context c, int id) {
        return c.getSharedPreferences("widget_" + id, Context.MODE_PRIVATE);
    }

    static File photo(Context c, int id) {
        return new File(c.getFilesDir(), "photo_" + id + ".jpg");
    }

    private static long newYear() {
        Calendar c = Calendar.getInstance();
        int year = c.get(Calendar.YEAR) + 1;
        c.clear();
        c.set(year, Calendar.JANUARY, 1);
        return c.getTimeInMillis();
    }

    static Event load(Context c, int id) {
        SharedPreferences p = prefs(c, id);
        Event e = new Event();
        if (p.getAll().isEmpty()) return e;
        e.name = p.getString("name", e.name);
        e.theme = p.getInt("theme", p.contains("bg") ? Theme.CUSTOM : 0);
        e.background = p.getInt("bg", e.background);
        // Version 1.x did not record this, so remember the first time we saw the widget.
        if (!p.contains("created")) p.edit().putLong("created", e.created).apply();
        e.created = p.getLong("created", e.created);
        e.units = p.getInt("units", p.getBoolean("months", true) ? MONTHS : DAYS);
        e.textScale = p.getInt("textScale", 100);
        e.dim = p.getInt("dim", 0);
        e.align = p.getInt("align", AUTO);
        e.focusX = p.getInt("focusX", 50);
        e.focusY = p.getInt("focusY", 50);
        e.finishText = p.getString("finishText", "");
        e.notify = p.getBoolean("notify", false);
        e.remind = p.getBoolean("remind", false);
        e.countUp = p.getBoolean("countUp", false);
        e.percent = p.getBoolean("percent", false);
        e.daily = p.getBoolean("daily", false);
        e.tapPrecise = p.getBoolean("tapPrecise", false);
        e.tiles = p.getBoolean("tiles", true);
        e.info = p.getInt("info", NO_INFO);
        e.period = p.getInt("period", Countdown.YEAR);
        e.pinned = p.getBoolean("pinned", false);
        e.remindWeek = p.getBoolean("remindWeek", false);
        e.remindHour = p.getBoolean("remindHour", false);
        e.anniversary = p.getBoolean("anniversary", false);
        e.progress = p.getBoolean("progress", true);
        e.showDate = p.getBoolean("showDate", true);
        if (p.contains("yearly")) {
            e.yearly = p.getBoolean("yearly", false);
            e.date = p.getLong("date", e.date);
            e.textColor = p.getInt("textColor", 0);
        } else {
            // Widgets made by version 1.x: "annual" meant "until the next New Year".
            e.yearly = p.getBoolean("annual", true);
            if (!e.yearly) e.date = p.getLong("date", e.date);
            if (e.theme == Theme.CUSTOM) e.textColor = p.getInt("color", 0xffb5d9ff);
        }
        return e;
    }

    void save(Context c, int id) {
        prefs(c, id).edit().clear()
                .putString("name", name).putLong("date", date).putBoolean("yearly", yearly)
                .putInt("units", units)
                .putInt("textScale", textScale).putInt("dim", dim).putInt("align", align)
                .putInt("focusX", focusX).putInt("focusY", focusY).putString("finishText", finishText)
                .putBoolean("notify", notify).putBoolean("remind", remind).putBoolean("countUp", countUp)
                .putBoolean("percent", percent).putBoolean("daily", daily)
                .putBoolean("tapPrecise", tapPrecise).putBoolean("tiles", tiles).putInt("info", info).putInt("period", period)
                .putBoolean("pinned", pinned).putBoolean("remindWeek", remindWeek)
                .putBoolean("remindHour", remindHour).putBoolean("anniversary", anniversary).putBoolean("progress", progress).putBoolean("showDate", showDate)
                .putInt("theme", theme).putInt("bg", background).putInt("textColor", textColor)
                .putLong("created", created).apply();
    }

    Bundle toBundle() {
        Bundle b = new Bundle();
        b.putString("name", name);
        b.putLong("date", date);
        b.putLong("created", created);
        b.putBooleanArray("flags", new boolean[]{yearly, progress, showDate});
        b.putIntArray("more", new int[]{units, textScale, dim, align, focusX, focusY});
        b.putString("finishText", finishText);
        b.putBooleanArray("extra", new boolean[]{notify, remind, countUp, percent, daily, tapPrecise, tiles});
        b.putInt("info", info);
        b.putInt("period", period);
        b.putBooleanArray("v25", new boolean[]{pinned, remindWeek, remindHour, anniversary});
        b.putIntArray("look", new int[]{theme, background, textColor});
        if (pendingPhoto != null) b.putString("photo", pendingPhoto.getPath());
        return b;
    }

    static Event fromBundle(Bundle b) {
        Event e = new Event();
        e.name = b.getString("name");
        e.date = b.getLong("date");
        e.created = b.getLong("created");
        boolean[] f = b.getBooleanArray("flags");
        e.yearly = f[0];
        e.progress = f[1];
        e.showDate = f[2];
        int[] more = b.getIntArray("more");
        e.units = more[0];
        e.textScale = more[1];
        e.dim = more[2];
        e.align = more[3];
        e.focusX = more[4];
        e.focusY = more[5];
        e.finishText = b.getString("finishText");
        boolean[] x = b.getBooleanArray("extra");
        e.notify = x[0];
        e.remind = x[1];
        e.countUp = x[2];
        e.percent = x[3];
        e.daily = x[4];
        e.tapPrecise = x[5];
        e.tiles = x[6];
        e.info = b.getInt("info");
        e.period = b.getInt("period");
        boolean[] y = b.getBooleanArray("v25");
        if (y != null) {
            e.pinned = y[0];
            e.remindWeek = y[1];
            e.remindHour = y[2];
            e.anniversary = y[3];
        }
        int[] look = b.getIntArray("look");
        e.theme = look[0];
        e.background = look[1];
        e.textColor = look[2];
        if (b.getString("photo") != null) e.pendingPhoto = new File(b.getString("photo"));
        return e;
    }

    /** Everything the user can change, to tell whether there is something to save. */
    String signature() {
        return name + '|' + date + '|' + yearly + progress + showDate + notify + remind + countUp + percent + daily
                + '|' + units + ',' + textScale + ',' + dim + ',' + align + ',' + focusX + ',' + focusY
                + ',' + theme + ',' + background + ',' + textColor + '|' + finishText + '|' + pendingPhoto + tapPrecise + tiles + info + pinned + remindWeek + remindHour + anniversary + period;
    }

    /** How many years will have passed at the next (or today's) occurrence; 0 when not applicable. */
    int years(long now) {
        if (!anniversary || !yearly || period != Countdown.YEAR) return 0;
        Calendar first = Calendar.getInstance(), next = Calendar.getInstance();
        first.setTimeInMillis(date);
        next.setTimeInMillis(arrived(now) ? now : target(now));
        return Math.max(0, next.get(Calendar.YEAR) - first.get(Calendar.YEAR));
    }

    /** True when a passed one-off event should show how long ago it was. */
    boolean countingUp(long now) {
        return countUp && !yearly && date <= now;
    }

    /** The moment being counted down to. */
    long target(long now) {
        return yearly ? Countdown.next(date, now, TimeZone.getDefault(), period) : date;
    }

    /** True once a one-off event has passed, and for the rest of the day of a yearly one. */
    boolean arrived(long now) {
        if (!yearly) return date <= now;
        TimeZone zone = TimeZone.getDefault();
        long last = Countdown.previous(date, now, zone, period);
        // A widget created today must not celebrate an occurrence that was before it existed.
        return last >= created && Countdown.sameDay(last, now, zone);
    }

    float fraction(long now) {
        long end = target(now);
        long start = yearly ? Countdown.previous(date, now, TimeZone.getDefault(), period) : created;
        if (end <= start) return 1f;
        return Math.max(0f, Math.min(1f, (now - start) / (float) (end - start)));
    }
}
