package dev.air.count;

import java.util.Calendar;
import java.util.Random;
import java.util.TimeZone;

public class CountdownTest {
    static final TimeZone MOSCOW = TimeZone.getTimeZone("Europe/Moscow");
    static final TimeZone BERLIN = TimeZone.getTimeZone("Europe/Berlin");

    static long at(TimeZone z, int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(z);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static void parts(long now, long end, boolean useMonths, TimeZone z, int months, int days) {
        Countdown c = Countdown.between(now, end, useMonths, z);
        check(c.months == months && c.days == days, "got " + c.months + "m " + c.days + "d, want " + months + "m " + days + "d");
    }

    public static void main(String[] args) {
        TimeZone z = MOSCOW;
        parts(at(z, 2026, 12, 28, 0), at(z, 2027, 1, 1, 0), true, z, 0, 4);
        parts(at(z, 2027, 1, 31, 0), at(z, 2027, 3, 31, 0), true, z, 2, 0);
        parts(at(z, 2027, 2, 28, 12), at(z, 2027, 3, 31, 0), true, z, 0, 30);
        parts(at(z, 2027, 1, 1, 0), at(z, 2028, 1, 1, 0), false, z, 0, 365);
        parts(at(z, 2027, 1, 1, 0), at(z, 2027, 1, 1, 0), true, z, 0, 0);
        // Spring-forward day in Berlin is 23 hours long but still counts as one day.
        parts(at(BERLIN, 2027, 3, 27, 12), at(BERLIN, 2027, 3, 28, 12), true, BERLIN, 0, 1);

        long leap = at(z, 2028, 2, 29, 10);
        check(Countdown.nextYearly(leap, at(z, 2029, 1, 1, 0), z) == at(z, 2029, 2, 28, 10), "leap clamp");
        check(Countdown.nextYearly(leap, at(z, 2031, 6, 1, 0), z) == at(z, 2032, 2, 29, 10), "leap restore");
        check(Countdown.previousYearly(leap, at(z, 2029, 1, 1, 0), z) == leap, "previous");

        check(Countdown.plural(1, "a", "b", "c").equals("a"), "1");
        check(Countdown.plural(3, "a", "b", "c").equals("b"), "3");
        check(Countdown.plural(11, "a", "b", "c").equals("c"), "11");
        check(Countdown.plural(21, "a", "b", "c").equals("a"), "21");
        check(Countdown.plural(112, "a", "b", "c").equals("c"), "112");

        // Monday 28 December 2026 to Friday 1 January 2027.
        check(Countdown.nights(at(z, 2026, 12, 28, 7), at(z, 2027, 1, 1, 0), z) == 4, "nights");
        check(Countdown.weekendDays(at(z, 2026, 12, 28, 7), at(z, 2027, 1, 1, 0), z) == 0, "no weekend");
        check(Countdown.weekendDays(at(z, 2026, 12, 28, 7), at(z, 2027, 1, 11, 0), z) == 4, "two weekends");

        // Friday 18:00, asked on Monday 28 December 2026.
        long friday = at(z, 2026, 1, 2, 18), monday = at(z, 2026, 12, 28, 12);
        check(Countdown.next(friday, monday, z, Countdown.WEEK) == at(z, 2027, 1, 1, 18), "next week");
        check(Countdown.previous(friday, monday, z, Countdown.WEEK) == at(z, 2026, 12, 25, 18), "previous week");
        check(Countdown.next(friday, at(z, 2027, 1, 1, 18), z, Countdown.WEEK) == at(z, 2027, 1, 8, 18), "on the moment");
        long last = at(z, 2026, 1, 31, 9);
        check(Countdown.next(last, at(z, 2027, 2, 1, 0), z, Countdown.MONTH) == at(z, 2027, 2, 28, 9), "short month");
        check(Countdown.next(last, at(z, 2027, 2, 28, 10), z, Countdown.MONTH) == at(z, 2027, 3, 31, 9), "after short month");
        check(Countdown.previous(last, at(z, 2027, 1, 1, 0), z, Countdown.MONTH) == at(z, 2026, 12, 31, 9), "previous month");

        Random r = new Random(1);
        long start = at(z, 2026, 1, 1, 0);
        for (int i = 0; i < 20_000; i++) {
            TimeZone zone = i % 2 == 0 ? MOSCOW : BERLIN;
            long now = start + (long) (r.nextDouble() * 1500 * Countdown.DAY);
            long end = now + 1 + (long) (r.nextDouble() * 900 * Countdown.DAY);
            for (boolean m : new boolean[]{true, false}) {
                Countdown c = Countdown.between(now, end, m, zone);
                long rest = c.boundary - now;
                check(c.months >= 0 && c.days >= 0, "negative");
                check(rest >= 0 && rest <= 25 * 3_600_000L, "remainder " + rest + " for " + now + " -> " + end);
            }
        }
        System.out.println("Countdown tests passed");
    }
}
