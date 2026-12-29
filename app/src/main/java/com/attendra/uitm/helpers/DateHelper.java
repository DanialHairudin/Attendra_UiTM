package com.attendra.uitm.helpers;

import androidx.annotation.Nullable;
import com.attendra.uitm.model.Semester;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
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

        /** The semester this time is in, by month only (used when the semesters node has no dates). */
        public static String semesterOf(long time) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(time);
            return label(indexOf(day));
        }

        /**
         * The seed code (semesters/{code}) of a saved label:
         * "September 2026 – February 2027" → "20264", "March–August 2027" → "20272".
         * A code is returned as it is. Null if the label can't be read.
         */
        @Nullable
        public static String codeOf(@Nullable String semester) {
            if (semester == null) return null;
            // STEP 1: already a code, e.g. "20264"
            if (semester.matches("\\d{5}")) return semester;
            // STEP 2: the first year in the label, plus 4 (September) or 2 (March)
            Matcher m = YEAR.matcher(semester);
            if (!m.find()) return null;
            if (semester.startsWith("September")) {
                return m.group(1) + "4";
            }
            return m.group(1) + "2";
        }

        /**
         * The semester running at this time, from the dates in the semesters node. The next
         * semester takes over on the day after endDate. If endDate is not filled in yet, it takes
         * over on its own Week 1 Monday. After the last semester, the last one stays.
         * Null if no semester has usable dates.
         */
        @Nullable
        public static Semester runningOn(Collection<Semester> semesters, long time) {
            // STEP 1: usable semesters only, earliest first
            List<Semester> list = new ArrayList<>();
            for (Semester sem : semesters) {
                if (RecurringWeeks.isUsable(sem)) {
                    list.add(sem);
                }
            }
            if (list.isEmpty()) return null;
            Collections.sort(list, new Comparator<Semester>() {
                @Override
                public int compare(Semester a, Semester b) {
                    return Long.compare(RecurringWeeks.parseDay(a.week1Monday),
                            RecurringWeeks.parseDay(b.week1Monday));
                }
            });
            // STEP 2: the first one that has not ended
            long today = Formats.startOfDay(time);
            for (int i = 0; i < list.size() - 1; i++) {
                long lastDay = RecurringWeeks.parseDay(list.get(i).endDate);
                boolean ended;
                if (lastDay > 0) {
                    ended = today > lastDay;
                } else {
                    ended = today >= RecurringWeeks.parseDay(list.get(i + 1).week1Monday);
                }
                if (!ended) return list.get(i);
            }
            return list.get(list.size() - 1);
        }

        /**
         * "September 2026 – February 2027", or "March – July 2027" within one year: the months of
         * Week 1 and of endDate. If endDate is not filled in yet, the semester's own label.
         */
        @Nullable
        public static String monthsOf(@Nullable Semester sem) {
            if (sem == null) return null;
            long first = RecurringWeeks.parseDay(sem.week1Monday);
            long last = RecurringWeeks.parseDay(sem.endDate);
            if (first <= 0 || last < first) {
                if (sem.label == null) return null;
                return sem.label.replace(" - ", " – ");
            }
            SimpleDateFormat year = new SimpleDateFormat("yyyy", Locale.ENGLISH);
            SimpleDateFormat monthYear = new SimpleDateFormat("MMMM yyyy", Locale.ENGLISH);
            String from = monthYear.format(new Date(first));
            if (year.format(new Date(first)).equals(year.format(new Date(last)))) {
                from = new SimpleDateFormat("MMMM", Locale.ENGLISH).format(new Date(first));
            }
            return from + " – " + monthYear.format(new Date(last));
        }

        /**
         * The code of the semester a session at this time counts for: a semester lasts until the
         * next one's Week 1, so exam weeks and the semester break still belong to it. Outside the
         * dates in the semesters node, the month decides.
         */
        public static String codeForSession(Collection<Semester> semesters, long time) {
            return orByMonth(startedBy(semesters, time), semesters, time);
        }

        /**
         * The code of the current semester, the same one as the banner (see runningOn). Outside the
         * dates in the semesters node, the month decides.
         */
        public static String currentCode(Collection<Semester> semesters, long time) {
            if (startedBy(semesters, time) == null) return codeOf(semesterOf(time));
            return orByMonth(runningOn(semesters, time), semesters, time);
        }

        /** The latest semester whose Week 1 has started at this time, or null. */
        @Nullable
        private static Semester startedBy(Collection<Semester> semesters, long time) {
            Semester found = null;
            for (Semester sem : semesters) {
                if (!RecurringWeeks.isUsable(sem)) continue;
                long week1 = RecurringWeeks.parseDay(sem.week1Monday);
                if (week1 > time) continue;
                if (found == null || week1 > RecurringWeeks.parseDay(found.week1Monday)) {
                    found = sem;
                }
            }
            return found;
        }

        /** The code of the semester after this one: "20264" → "20272" → "20274". */
        public static String nextCode(String code) {
            int year = Integer.parseInt(code.substring(0, 4));
            if (code.endsWith("4")) return (year + 1) + "2";
            return year + "4";
        }

        /** The label of a code, from the semesters node, or from the code if it is not there. */
        public static String labelOf(Collection<Semester> semesters, String code) {
            for (Semester sem : semesters) {
                if (code.equals(sem.code)) {
                    String months = monthsOf(sem);
                    if (months != null) return months;
                }
            }
            int year = Integer.parseInt(code.substring(0, 4));
            if (code.endsWith("4")) return label(year * 2 + 1);
            return label(year * 2);
        }

        /** The semester's code, or the month's code if there is none or the calendar has run out. */
        private static String orByMonth(@Nullable Semester sem, Collection<Semester> semesters,
                                        long time) {
            String byMonth = codeOf(semesterOf(time));
            if (sem == null || sem.code == null) return byMonth;
            boolean last = startedBy(semesters, Long.MAX_VALUE) == sem;
            if (last && byMonth.compareTo(sem.code) > 0) return byMonth;
            return sem.code;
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

    }

    // ============================================================
    // SECTION: RecurringWeeks (was util/RecurringWeeks.java)
    // ============================================================

    /**
     * The week list of a "Repeat weekly" session. Normally the weeks follow the UiTM semester
     * calendar (seed node semesters/{code}): Week 1 is the semester's Week 1, a break week has no
     * number, the list ends at the last lecture week and weeks whose class has ended are hidden.
     * If the semester dates are not set, the old list is used: Week 1 is the chosen date, 14 weeks.
     * The lecturer can untick weeks with no class and move one week (Edit).
     * Plain Java (no Android), so the maths can be unit tested.
     */
    // Idea: Google Calendar "Repeat weekly", Moodle Attendance "Repeat the session above as follows" (idea only) - https://github.com/danmarsden/moodle-mod_attendance
    // Idea: NUSMods academicCalendar.ts, a recess week gets no week number and the numbering carries on after it (idea only, no code copied, MIT) - https://github.com/nusmodifications/nusmods/blob/master/packages/nusmoderator/src/academicCalendar.ts
    public static final class RecurringWeeks {

        /** A semester has 14 teaching weeks. */
        public static final int DEFAULT_WEEKS = 14;
        public static final int MIN_WEEKS = 1;
        public static final int MAX_WEEKS = 20;
        /** Safety stop: no semester is longer than this many calendar weeks. */
        private static final int MAX_CALENDAR_WEEKS = 30;

        /** One row of the list: "[x] Week 3  Mon 26 Oct 2026  10:00 AM - 12:00 PM  [Edit]". */
        public static final class Week {
            /** UiTM week number 1, 2, 3 ... An unticked week keeps its number. 0 for a break row. */
            public int weekNo;
            /** False = no class this week (public holiday ...). */
            public boolean ticked = true;
            /** True after [Edit]: this week has its own date and time. */
            public boolean changed;
            /** True for a break week (grey row, no number, can't be ticked). */
            public boolean isBreak;
            /** Break rows only: "Mid-semester break". */
            public String breakLabel;
            public long start;
            public long end;
        }

        /** The week list of one semester, and the last week whose class has ended. */
        public static final class SemesterWeeks {
            /** The rows to show: future weeks only, break rows included. */
            public final List<Week> weeks = new ArrayList<>();
            /** For "Weeks 1-10 have passed": 10. 0 = no week has passed yet. */
            public int lastPassedWeek;
        }

        private RecurringWeeks() {
        }

        // ------------------------------------------------------------ semester calendar

        /**
         * Builds the rows of one semester. The chosen date gives the day of the week (Monday,
         * Tuesday ...) and the list starts at that date's week. The times give the clock times.
         * Rows from {@code old} keep their tick, and an edited row keeps its own date and time.
         */
        public static SemesterWeeks build(Semester sem, long chosenStart, long chosenEnd, long now,
                                          List<Week> old) {
            SemesterWeeks result = new SemesterWeeks();
            long monday1 = parseDay(sem.week1Monday);

            // STEP 1: the chosen day of the week (Mon = 0 ... Sun = 6) and the clock times
            long chosenMonday = Formats.startOfWeek(chosenStart);
            int dayOffset = daysSinceMonday(chosenStart);
            int startMinute = minuteOfDay(chosenStart);
            int endMinute = minuteOfDay(chosenEnd);
            int lectureWeeks = Math.max(MIN_WEEKS, Math.min(MAX_WEEKS, sem.lectureWeeks));

            // STEP 2: walk the calendar weeks until the last lecture week
            int lectureNo = 0;
            for (int k = 0; lectureNo < lectureWeeks && k < MAX_CALENDAR_WEEKS; k++) {
                long monday = addWeeks(monday1, k);
                long day = addDays(monday, dayOffset);
                Week w = new Week();
                w.start = atMinute(day, startMinute);
                w.end = atMinute(day, endMinute);

                Semester.BreakWeek br = breakOn(sem, monday);
                if (br != null) {
                    // STEP 3: a break week has no number and can't be ticked (UiTM numbering)
                    w.isBreak = true;
                    w.ticked = false;
                    w.breakLabel = br.label;
                } else {
                    // STEP 4: a lecture week gets the next number
                    lectureNo++;
                    w.weekNo = lectureNo;
                    if (breakOn(sem, day) != null) {
                        w.ticked = false; // e.g. a Sunday class on the first day of the break
                    }
                    // Keep what the lecturer already did to this week
                    Week before = find(old, lectureNo);
                    if (before != null) {
                        w.ticked = before.ticked;
                        if (before.changed) {
                            w.changed = true;
                            w.start = before.start;
                            w.end = before.end;
                        }
                    }
                }

                // STEP 5: a week whose class has already ended is not shown, only counted as
                // "passed". A class that is running now is still shown (same as a single session).
                if (w.end <= now) {
                    if (!w.isBreak) {
                        result.lastPassedWeek = w.weekNo;
                    }
                    continue;
                }
                // STEP 6: weeks before the chosen date's week are not shown either
                if (monday < chosenMonday) continue;
                result.weeks.add(w);
            }
            return result;
        }

        /** True if this semester's dates can be used (Week 1 Monday is a date, weeks >= 1). */
        public static boolean isUsable(@Nullable Semester sem) {
            return sem != null && parseDay(sem.week1Monday) > 0 && sem.lectureWeeks >= MIN_WEEKS;
        }

        /** True if {@code time} is between Week 1 Monday and the end of the last lecture week. */
        public static boolean contains(Semester sem, long time) {
            if (!isUsable(sem)) return false;
            long first = parseDay(sem.week1Monday);
            // STEP 1: count calendar weeks (breaks included) until the last lecture week
            int lectureNo = 0;
            int k = 0;
            while (lectureNo < sem.lectureWeeks && k < MAX_CALENDAR_WEEKS) {
                if (breakOn(sem, addWeeks(first, k)) == null) {
                    lectureNo++;
                }
                k++;
            }
            // STEP 2: the semester ends on the Monday after that week
            return time >= first && time < addWeeks(first, k);
        }

        /** The break that contains this day, or null. */
        @Nullable
        private static Semester.BreakWeek breakOn(Semester sem, long day) {
            if (sem.breakWeeks == null) return null;
            long midnight = Formats.startOfDay(day);
            for (Semester.BreakWeek br : sem.breakWeeks) {
                long from = parseDay(br.start);
                long to = parseDay(br.end);
                if (from > 0 && to > 0 && midnight >= from && midnight <= to) {
                    return br;
                }
            }
            return null;
        }

        /** "2026-09-28" to midnight of that day (phone time), or -1 if it can't be read. */
        public static long parseDay(@Nullable String text) {
            if (text == null) return -1;
            String[] parts = text.trim().split("-");
            if (parts.length != 3) return -1;
            try {
                Calendar c = Calendar.getInstance();
                c.clear();
                c.set(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1,
                        Integer.parseInt(parts[2]));
                return c.getTimeInMillis();
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        /** Mon = 0, Tue = 1 ... Sun = 6. */
        private static int daysSinceMonday(long time) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(time);
            return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        }

        /** Minutes after midnight, e.g. 10:30 AM = 630. */
        private static int minuteOfDay(long time) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(time);
            return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        }

        /** The same day at this clock time. */
        private static long atMinute(long day, int minute) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(Formats.startOfDay(day));
            c.set(Calendar.HOUR_OF_DAY, minute / 60);
            c.set(Calendar.MINUTE, minute % 60);
            return c.getTimeInMillis();
        }

        /** {@code days} days later, same clock time. */
        private static long addDays(long time, int days) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(time);
            c.add(Calendar.DAY_OF_YEAR, days);
            return c.getTimeInMillis();
        }

        // ------------------------------------------------------------ no semester dates

        /**
         * Used only when the semester dates are not set. Builds one row per week. Week n starts
         * (n - 1) weeks after Week 1, at the same clock time.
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

        /** The ticked weeks only (one session each). Break rows are never ticked. */
        public static List<Week> ticked(List<Week> weeks) {
            List<Week> list = new ArrayList<>();
            for (Week w : weeks) {
                if (w.ticked && !w.isBreak) {
                    list.add(w);
                }
            }
            return list;
        }

        /** The numbers of the unticked weeks, e.g. [8]. Break rows have no number, so not here. */
        public static List<Integer> skipped(List<Week> weeks) {
            List<Integer> list = new ArrayList<>();
            for (Week w : weeks) {
                if (!w.ticked && !w.isBreak) {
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
