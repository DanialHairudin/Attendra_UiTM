package com.attendra.uitm.helpers;

import androidx.annotation.Nullable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dates and weeks: on-screen date/time formats (Formats), UiTM semester labels (SemesterUtil) and the week list of a "Repeat weekly" session (RecurringWeeks).
 */
public final class DateHelper {

    private DateHelper() {
    }

    // ============================================================
    // SECTION: Formats (was util/Formats.java)
    // ============================================================

    /** Date, time and list formats used on screen. */
    public static final class Formats {
    
        private Formats() {
        }
    
        /** "Tuesday, 29 September" */
        public static String dateLine(long time) {
            return new SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(new Date(time));
        }
    
        /** "Tue, 29 Sep" */
        public static String shortDate(long time) {
            return new SimpleDateFormat("EEE, d MMM", Locale.ENGLISH).format(new Date(time));
        }
    
        /** "2:00 PM" */
        public static String time(long time) {
            return new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(time));
        }
    
        /** "2:00–3:30 PM", or "11:00 AM–12:30 PM" when the halves differ. */
        public static String timeRange(long start, long end) {
            String a = time(start);
            String b = time(end);
            String amPmA = a.substring(a.length() - 2);
            String amPmB = b.substring(b.length() - 2);
            if (amPmA.equals(amPmB)) {
                a = a.substring(0, a.length() - 3);
            }
            return a + "–" + b;
        }
    
        /** Midnight at the start of the day that contains `time`. */
        public static long startOfDay(long time) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(time);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        }
    
        /** "29" (History rows). */
        public static String dayOfMonth(long time) {
            return new SimpleDateFormat("d", Locale.ENGLISH).format(new Date(time));
        }
    
        /** "Sep" (History rows). */
        public static String shortMonth(long time) {
            return new SimpleDateFormat("MMM", Locale.ENGLISH).format(new Date(time));
        }
    
        /** "2026-09-29 14:05" (CSV export: sorts correctly in a spreadsheet). */
        public static String isoDateTime(long time) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).format(new Date(time));
        }
    
        /** Midnight on the Monday of the week that contains `time` (History "This week"). */
        public static long startOfWeek(long time) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(startOfDay(time));
            int daysSinceMonday = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Mon=0 … Sun=6
            c.add(Calendar.DAY_OF_MONTH, -daysSinceMonday);
            return c.getTimeInMillis();
        }
    
        /** True if both times fall on the same calendar day. */
        public static boolean sameDay(long a, long b) {
            return startOfDay(a) == startOfDay(b);
        }
    
        /** Groups written: "CDCS2405A, B, C". */
        public static String groups(List<String> ids) {
            if (ids.isEmpty()) return "";
            String first = ids.get(0);
            String stem = first.substring(0, first.length() - 1);
            List<String> parts = new ArrayList<>();
            parts.add(first);
            for (int i = 1; i < ids.size(); i++) {
                String id = ids.get(i);
                boolean sameStem = id.length() == first.length() && id.startsWith(stem);
                if (sameStem) {
                    parts.add(id.substring(id.length() - 1));
                } else {
                    parts.add(id);
                }
            }
            return String.join(", ", parts);
        }
    
        /** Percentage 0–100 rounded, e.g. 46 of 50 → 92. */
        public static int percent(int part, int total) {
            if (total == 0) {
                return 0;
            }
            return Math.round(part * 100f / total);
        }
    }

    // ============================================================
    // SECTION: SemesterUtil (was util/SemesterUtil.java)
    // ============================================================

    /**
     * UiTM academic sessions (semesters), as the labels saved in
     * teachingAssignments/{uid}/{key}/semester.
     */
    public static final class SemesterUtil {

        /** Calendar months (0 = January) where each session starts. */
        private static final int FIRST_START = Calendar.MARCH;
        private static final int SECOND_START = Calendar.SEPTEMBER;

        private static final Pattern YEAR = Pattern.compile("(\\d{4})");

        private SemesterUtil() {
        }

        /** The session running today. */
        public static String currentSemester() {
            return label(indexOf(Calendar.getInstance()));
        }

        /** The semester this time is in (sessions do not save a semester). */
        public static String semesterOf(long time) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(time);
            return label(indexOf(day));
        }

        /** For the Semester dropdown: the current session and the next one. */
        public static List<String> options() {
            int now = indexOf(Calendar.getInstance());
            List<String> list = new ArrayList<>();
            list.add(label(now));
            list.add(label(now + 1));
            return list;
        }

        /** True if this assignment counts as the current semester. */
        public static boolean isCurrent(@Nullable String semester) {
            return semester == null || semester.equals(currentSemester());
        }

        /** True for a session that ended before the current one (read-only in the list). */
        public static boolean isPast(@Nullable String semester) {
            int index = parse(semester);
            return index >= 0 && index < indexOf(Calendar.getInstance());
        }

        // Each session gets a number, so sessions can be compared and counted: year * 2 for
        // March–August, year * 2 + 1 for September–February.

        /** The number of the semester this day is in. */
        private static int indexOf(Calendar day) {
            int year = day.get(Calendar.YEAR);
            int month = day.get(Calendar.MONTH);
            if (month >= SECOND_START) return year * 2 + 1;
            if (month >= FIRST_START) return year * 2;
            return (year - 1) * 2 + 1; // January–February: still last September's session
        }

        /** The text for a semester number. */
        private static String label(int index) {
            int year = index / 2;
            if (index % 2 == 0) {
                return "March–August " + year;
            }
            return "September " + year + " – February " + (year + 1);
        }

        /** The number of a saved label, or -1 if it can't be read. */
        private static int parse(@Nullable String semester) {
            if (semester == null) return -1;
            Matcher m = YEAR.matcher(semester);
            if (!m.find()) return -1;
            int year = Integer.parseInt(m.group(1));
            if (semester.startsWith("September")) {
                return year * 2 + 1;
            }
            return year * 2;
        }
    }

    // ============================================================
    // SECTION: RecurringWeeks (was util/RecurringWeeks.java)
    // ============================================================

    /**
     * The week list of a "Repeat weekly" session. The LECTURER picks the date of Week 1 and the number
     * of weeks, unticks weeks with no class and can move one week. There is no university calendar.
     * Plain Java (no Android), so the maths can be unit tested.
     */
    // Idea: Google Calendar "Repeat weekly", Moodle Attendance "Repeat the session above as follows" (idea only) - https://github.com/danmarsden/moodle-mod_attendance
    public static final class RecurringWeeks {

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
}
