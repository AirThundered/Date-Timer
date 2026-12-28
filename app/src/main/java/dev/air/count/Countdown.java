package dev.air.count;

import java.util.Calendar;
import java.util.TimeZone;

/** Calendar maths for the countdown. Plain Java, so it can be tested without Android. */
final class Countdown {
    static final long DAY = 86_400_000L;

    final int months;
    final int days;
    /** Moment when the running clock reaches zero and months/days must be recalculated. */
    final long boundary;

    private Countdown(int months, int days, long boundary) {
        this.months = months;
        this.days = days;
        this.boundary = boundary;
    }

    /** For the hours-only format: the clock runs straight to the event. */
    static Countdown hoursOnly(long end) {
        return new Countdown(0, 0, end);
    }

    static Countdown between(long now, long end, boolean useMonths, TimeZone zone) {
        if (end <= now) return new Countdown(0, 0, end);
        int months = 0;
        if (useMonths) {
            while (months < 120_000 && back(end, months + 1, 0, zone) >= now) months++;
        }
        // Always subtract from the original date: chaining month steps loses days 29-31.
        int days = (int) Math.max(0, (back(end, months, 0, zone) - now) / DAY - 2);
        while (back(end, months, days + 1, zone) >= now) days++;
        return new Countdown(months, days, back(end, months, days, zone));
    }

    private static long back(long end, int months, int days, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(end);
        c.add(Calendar.MONTH, -months);
        c.add(Calendar.DAY_OF_MONTH, -days);
        return c.getTimeInMillis();
    }

    /** The yearly occurrence of {@code base} in the given year; 29 February falls back to the 28th. */
    static long inYear(long base, int year, TimeZone zone) {
        Calendar source = Calendar.getInstance(zone);
        source.setTimeInMillis(base);
        Calendar c = Calendar.getInstance(zone);
        c.clear();
        c.set(year, source.get(Calendar.MONTH), 1,
                source.get(Calendar.HOUR_OF_DAY), source.get(Calendar.MINUTE), source.get(Calendar.SECOND));
        c.set(Calendar.DAY_OF_MONTH,
                Math.min(source.get(Calendar.DAY_OF_MONTH), c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return c.getTimeInMillis();
    }

    static long nextYearly(long base, long now, TimeZone zone) {
        int year = year(now, zone);
        long t = inYear(base, year, zone);
        return t > now ? t : inYear(base, year + 1, zone);
    }

    static long previousYearly(long base, long now, TimeZone zone) {
        int year = year(now, zone);
        long t = inYear(base, year, zone);
        return t <= now ? t : inYear(base, year - 1, zone);
    }

    static final int YEAR = 0, MONTH = 1, WEEK = 2;

    /** First occurrence after now of an event that repeats with the given period. */
    static long next(long base, long now, TimeZone zone, int period) {
        if (period == WEEK) return weekly(base, now, zone, 0);
        if (period == MONTH) {
            long t = inMonth(base, now, 0, zone);
            return t > now ? t : inMonth(base, now, 1, zone);
        }
        return nextYearly(base, now, zone);
    }

    /** Last occurrence that is not after now. */
    static long previous(long base, long now, TimeZone zone, int period) {
        if (period == WEEK) return weekly(base, now, zone, -7);
        if (period == MONTH) {
            long t = inMonth(base, now, 0, zone);
            return t <= now ? t : inMonth(base, now, -1, zone);
        }
        return previousYearly(base, now, zone);
    }

    /** The occurrence in the month of now plus offset; day 31 falls back to the last day. */
    private static long inMonth(long base, long now, int offset, TimeZone zone) {
        Calendar source = Calendar.getInstance(zone);
        source.setTimeInMillis(base);
        Calendar month = Calendar.getInstance(zone);
        month.setTimeInMillis(now);
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.add(Calendar.MONTH, offset);
        Calendar c = Calendar.getInstance(zone);
        c.clear();
        c.set(month.get(Calendar.YEAR), month.get(Calendar.MONTH), 1,
                source.get(Calendar.HOUR_OF_DAY), source.get(Calendar.MINUTE), source.get(Calendar.SECOND));
        c.set(Calendar.DAY_OF_MONTH,
                Math.min(source.get(Calendar.DAY_OF_MONTH), c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return c.getTimeInMillis();
    }

    private static long weekly(long base, long now, TimeZone zone, int shiftDays) {
        Calendar source = Calendar.getInstance(zone);
        source.setTimeInMillis(base);
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, (source.get(Calendar.DAY_OF_WEEK) - c.get(Calendar.DAY_OF_WEEK) + 7) % 7);
        c.set(Calendar.HOUR_OF_DAY, source.get(Calendar.HOUR_OF_DAY));
        c.set(Calendar.MINUTE, source.get(Calendar.MINUTE));
        c.set(Calendar.SECOND, source.get(Calendar.SECOND));
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 7);
        c.add(Calendar.DAY_OF_MONTH, shiftDays);
        return c.getTimeInMillis();
    }

    static boolean sameDay(long a, long b, TimeZone zone) {
        Calendar x = Calendar.getInstance(zone), y = Calendar.getInstance(zone);
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR)
                && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    /** Number of midnights until the event: how many times one still has to sleep. */
    static int nights(long now, long end, TimeZone zone) {
        int n = 0;
        for (long t = nextMidnight(now, zone); t <= end && n < 40_000; t = nextMidnight(t, zone)) n++;
        return n;
    }

    /** Saturdays and Sundays that start before the event, not counting today. */
    static int weekendDays(long now, long end, TimeZone zone) {
        int n = 0, seen = 0;
        Calendar c = Calendar.getInstance(zone);
        for (long t = nextMidnight(now, zone); t < end && seen < 40_000; t = nextMidnight(t, zone), seen++) {
            c.setTimeInMillis(t);
            int day = c.get(Calendar.DAY_OF_WEEK);
            if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) n++;
        }
        return n;
    }

    static long nextMidnight(long now, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static int year(long time, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(time);
        return c.get(Calendar.YEAR);
    }

    static String plural(int n, String one, String few, String many) {
        int tens = n % 100, units = n % 10;
        if (tens >= 11 && tens <= 14) return many;
        if (units == 1) return one;
        return units >= 2 && units <= 4 ? few : many;
    }
}
