package com.attendra.uitm.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The week list of a "Repeat weekly" session. The LECTURER picks the date of Week 1 and the number
 * of weeks, unticks weeks with no class and can move one week. There is no university calendar.
 * Plain Java (no Android), so the maths can be unit tested.
 */
// Idea: Google Calendar "Repeat weekly", Moodle Attendance "Repeat the session above as follows" (idea only) - https://github.com/danmarsden/moodle-mod_attendance
public final class RecurringWeeks {

    /** A semester has 14 teaching weeks. */
    public static final int DEFAULT_WEEKS = 14;
    public static final int MIN_WEEKS = 1;
    public static final int MAX_WEEKS = 20;

    /** One row of the list: "[x] Week 3  Mon 26 Oct 2026  10:00 AM - 12:00 PM  [Edit]". */
    public static final class Week {
        /** 1, 2, 3 ... An unticked week keeps its number (Week 8 unticked, the next is Week 9). */
        public int weekNo;
        /** False = no class this week (mid-semester break, public holiday ...). */
        public boolean ticked = true;
        /** True after [Edit]: this week has its own date and time. */
        public boolean changed;
        public long start;
        public long end;
    }

    private RecurringWeeks() {
    }

    /**
     * Builds one row per week. Week n starts (n - 1) weeks after Week 1, at the same clock time.
     * Rows from {@code old} keep their tick, and an edited row keeps its own date and time.
     */
    public static List<Week> build(long firstStart, long firstEnd, int count, List<Week> old) {
        // STEP 1: keep the count inside 1 ... 20
        if (count < MIN_WEEKS) count = MIN_WEEKS;
        if (count > MAX_WEEKS) count = MAX_WEEKS;

        List<Week> weeks = new ArrayList<>();
        for (int n = 1; n <= count; n++) {
            // STEP 2: the normal date and time of week n
            Week w = new Week();
            w.weekNo = n;
            w.start = addWeeks(firstStart, n - 1);
            w.end = addWeeks(firstEnd, n - 1);

            // STEP 3: keep what the lecturer already did to this week
            Week before = find(old, n);
            if (before != null) {
                w.ticked = before.ticked;
                if (before.changed) {
                    w.changed = true;
                    w.start = before.start;
                    w.end = before.end;
                }
            }
            weeks.add(w);
        }
        return weeks;
    }

    /** The same clock time, {@code weeks} weeks later (Calendar, so a clock change can't shift it). */
    // Based on: Android API reference java.util.Calendar.add (DAY_OF_YEAR) - https://developer.android.com/reference/java/util/Calendar
    public static long addWeeks(long time, int weeks) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.add(Calendar.DAY_OF_YEAR, 7 * weeks);
        return c.getTimeInMillis();
    }

    /** Moves ONE week to a new date and time and marks it "(changed)". */
    public static void edit(List<Week> weeks, int weekNo, long start, long end) {
        Week w = find(weeks, weekNo);
        if (w == null) return;
        w.start = start;
        w.end = end;
        w.changed = true;
    }

    /** The ticked weeks only (one session each). */
    public static List<Week> ticked(List<Week> weeks) {
        List<Week> list = new ArrayList<>();
        for (Week w : weeks) {
            if (w.ticked) {
                list.add(w);
            }
        }
        return list;
    }

    /** The numbers of the unticked weeks, e.g. [8]. */
    public static List<Integer> skipped(List<Week> weeks) {
        List<Integer> list = new ArrayList<>();
        for (Week w : weeks) {
            if (!w.ticked) {
                list.add(w.weekNo);
            }
        }
        return list;
    }

    /** "1, 2, 3, 9": the week numbers of these rows. */
    public static String numbers(List<Week> weeks) {
        List<Integer> list = new ArrayList<>();
        for (Week w : weeks) {
            list.add(w.weekNo);
        }
        return join(list);
    }

    /** "8, 12". */
    public static String join(List<Integer> numbers) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(numbers.get(i));
        }
        return text.toString();
    }

    /** The row with this week number, or null. */
    private static Week find(List<Week> weeks, int weekNo) {
        if (weeks == null) return null;
        for (Week w : weeks) {
            if (w.weekNo == weekNo) {
                return w;
            }
        }
        return null;
    }
}
