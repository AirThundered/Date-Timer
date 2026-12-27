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
    boolean months = true;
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
        e.months = p.getBoolean("months", true);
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
                .putBoolean("months", months).putBoolean("progress", progress).putBoolean("showDate", showDate)
                .putInt("theme", theme).putInt("bg", background).putInt("textColor", textColor)
                .putLong("created", created).apply();
    }

    Bundle toBundle() {
        Bundle b = new Bundle();
        b.putString("name", name);
        b.putLong("date", date);
        b.putLong("created", created);
        b.putBooleanArray("flags", new boolean[]{yearly, months, progress, showDate});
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
        e.months = f[1];
        e.progress = f[2];
        e.showDate = f[3];
        int[] look = b.getIntArray("look");
        e.theme = look[0];
        e.background = look[1];
        e.textColor = look[2];
        if (b.getString("photo") != null) e.pendingPhoto = new File(b.getString("photo"));
        return e;
    }

    /** The moment being counted down to. */
    long target(long now) {
        return yearly ? Countdown.nextYearly(date, now, TimeZone.getDefault()) : date;
    }

    /** True once a one-off event has passed, and for the rest of the day of a yearly one. */
    boolean arrived(long now) {
        if (!yearly) return date <= now;
        TimeZone zone = TimeZone.getDefault();
        long last = Countdown.previousYearly(date, now, zone);
        // A widget created today must not celebrate an occurrence that was before it existed.
        return last >= created && Countdown.sameDay(last, now, zone);
    }

    float fraction(long now) {
        long end = target(now);
        long start = yearly ? Countdown.previousYearly(date, now, TimeZone.getDefault()) : created;
        if (end <= start) return 1f;
        return Math.max(0f, Math.min(1f, (now - start) / (float) (end - start)));
    }
}
