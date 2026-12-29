package com.attendra.uitm.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.attendra.uitm.model.Semester;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Week list maths checked against the UiTM Academic Calendar 2026/2027 (All Students), the same
 * dates as seed node semesters:
 * 20264: Week 1 = Mon 28 Sep 2026, lectures 28 Sep - 20 Dec (Weeks 1-12), break 21 - 27 Dec,
 *        lectures 28 Dec 2026 - 10 Jan 2027 (Weeks 13-14).
 * 20272: Week 1 = Mon 15 Mar 2027, lectures 15 Mar - 29 May (Weeks 1-11), break 30 May - 6 Jun,
 *        lectures 7 - 27 Jun 2027 (Weeks 12-14).
 * A break week has no number. All times are Malaysia time (UTC+8), like the phones the app runs on.
 */
public class RecurringWeeksUiTMTest {

    private static final TimeZone MYT = TimeZone.getTimeZone("Asia/Kuala_Lumpur");
    private TimeZone before;

    @Before
    public void useMalaysiaTime() {
        before = TimeZone.getDefault();
        TimeZone.setDefault(MYT); // DateHelper.RecurringWeeks uses Calendar.getInstance()
    }

    @After
    public void restoreTimeZone() {
        TimeZone.setDefault(before);
    }

    // ------------------------------------------------------------------ helpers

    /** A time in Malaysia: year, month (1-12), day, hour, minute. */
    private static long myt(int y, int m, int d, int hour, int minute) {
        Calendar c = Calendar.getInstance(MYT);
        c.clear();
        c.set(y, m - 1, d, hour, minute);
        return c.getTimeInMillis();
    }

    /** A semester like the seed data, with one break. */
    private static Semester semester(String code, String week1Monday, String breakStart,
                                     String breakEnd) {
        Semester sem = new Semester();
        sem.code = code;
        sem.label = code;
        sem.week1Monday = week1Monday;
        sem.lectureWeeks = 14;
        Semester.BreakWeek br = new Semester.BreakWeek();
        br.start = breakStart;
        br.end = breakEnd;
        br.label = "Mid-semester break";
        sem.breakWeeks.add(br);
        return sem;
    }

    private static Semester sept2026() {
        return semester("20264", "2026-09-28", "2026-12-21", "2026-12-27");
    }

    private static Semester march2027() {
        return semester("20272", "2027-03-15", "2027-05-30", "2027-06-06");
    }

    /** "W12 Mon 14 Dec 2026 10:00-12:00", or "BREAK Mon 21 Dec 2026 10:00-12:00". */
    private static String text(DateHelper.RecurringWeeks.Week w) {
        SimpleDateFormat day = new SimpleDateFormat("EEE d MMM yyyy HH:mm", Locale.ENGLISH);
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        day.setTimeZone(MYT);
        time.setTimeZone(MYT);
        String no = "W" + w.weekNo;
        if (w.isBreak) {
            no = "BREAK";
        }
        return no + " " + day.format(w.start) + "-" + time.format(w.end);
    }

    private static List<String> texts(List<DateHelper.RecurringWeeks.Week> weeks) {
        List<String> list = new ArrayList<>();
        for (DateHelper.RecurringWeeks.Week w : weeks) {
            list.add(text(w));
        }
        return list;
    }

    /** The whole semester for a Monday 10:00-12:00 class, built before the semester starts. */
    private static DateHelper.RecurringWeeks.SemesterWeeks mondaySept() {
        return DateHelper.RecurringWeeks.build(sept2026(), myt(2026, 9, 28, 10, 0),
                myt(2026, 9, 28, 12, 0), myt(2026, 9, 1, 8, 0), null);
    }

    // ------------------------------------------------- September 2026 semester (20264)

    @Test
    public void sept2026_weekNumbersFollowTheUiTMCalendar() {
        DateHelper.RecurringWeeks.SemesterWeeks list = mondaySept();
        List<DateHelper.RecurringWeeks.Week> weeks = list.weeks;

        assertEquals(Arrays.asList(
                "W1 Mon 28 Sep 2026 10:00-12:00", "W2 Mon 5 Oct 2026 10:00-12:00",
                "W3 Mon 12 Oct 2026 10:00-12:00", "W4 Mon 19 Oct 2026 10:00-12:00",
                "W5 Mon 26 Oct 2026 10:00-12:00", "W6 Mon 2 Nov 2026 10:00-12:00",
                "W7 Mon 9 Nov 2026 10:00-12:00", "W8 Mon 16 Nov 2026 10:00-12:00",
                "W9 Mon 23 Nov 2026 10:00-12:00", "W10 Mon 30 Nov 2026 10:00-12:00",
                "W11 Mon 7 Dec 2026 10:00-12:00", "W12 Mon 14 Dec 2026 10:00-12:00",
                "BREAK Mon 21 Dec 2026 10:00-12:00",
                "W13 Mon 28 Dec 2026 10:00-12:00", "W14 Mon 4 Jan 2027 10:00-12:00"),
                texts(weeks));

        // 28 Sep = Week 1, 7 Dec = Week 11, 21 Dec = break, 28 Dec = Week 13, 4 Jan 2027 = Week 14
        assertEquals(1, weeks.get(0).weekNo);
        assertEquals(11, weeks.get(10).weekNo);
        assertTrue(weeks.get(12).isBreak);
        assertEquals(0, weeks.get(12).weekNo);
        assertFalse(weeks.get(12).ticked);
        assertEquals("Mid-semester break", weeks.get(12).breakLabel);
        assertEquals(13, weeks.get(13).weekNo);
        assertEquals(14, weeks.get(14).weekNo);

        // 14 sessions, none in the break; the list ends at Week 14
        List<DateHelper.RecurringWeeks.Week> sessions = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(14, sessions.size());
        assertEquals("1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14",
                DateHelper.RecurringWeeks.numbers(sessions));
        assertTrue(DateHelper.RecurringWeeks.skipped(weeks).isEmpty()); // The break is not "skipped"
        assertEquals(0, list.lastPassedWeek);

        // 10:00 Malaysia = 02:00 UTC, also after the year changes
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(weeks.get(14).start);
        assertEquals(2, utc.get(Calendar.HOUR_OF_DAY));
    }

    /** The chosen date only gives the day of the week: a Friday class. */
    @Test
    public void sept2026_fridayClass_newYearUnticked() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 10, 2, 10, 0), myt(2026, 10, 2, 12, 0), myt(2026, 9, 1, 8, 0), null).weeks;
        assertEquals("W1 Fri 2 Oct 2026 10:00-12:00", text(weeks.get(0)));
        assertEquals("BREAK Fri 25 Dec 2026 10:00-12:00", text(weeks.get(12)));
        assertEquals("W13 Fri 1 Jan 2027 10:00-12:00", text(weeks.get(13)));
        assertEquals("W14 Fri 8 Jan 2027 10:00-12:00", text(weeks.get(14)));

        // Untick still works: no class on New Year's Day, Week 13 keeps its number
        weeks.get(13).ticked = false;
        List<DateHelper.RecurringWeeks.Week> sessions = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(13, sessions.size());
        assertEquals(Arrays.asList(13), DateHelper.RecurringWeeks.skipped(weeks));
        assertEquals("1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14",
                DateHelper.RecurringWeeks.numbers(sessions));
    }

    // ------------------------------------------------------------ past weeks hidden

    /**
     * Mon 7 Dec 2026 at 11:30 PM, Monday 10:00-11:00 PM class: today is Week 11 but the class has
     * ended, so the list starts at Week 12, then the break, Week 13 and Week 14.
     */
    @Test
    public void pastWeeksHidden_todayClassEnded() {
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 12, 7, 22, 0), myt(2026, 12, 7, 23, 0), myt(2026, 12, 7, 23, 30), null);
        assertEquals(Arrays.asList(
                "W12 Mon 14 Dec 2026 22:00-23:00",
                "BREAK Mon 21 Dec 2026 22:00-23:00",
                "W13 Mon 28 Dec 2026 22:00-23:00",
                "W14 Mon 4 Jan 2027 22:00-23:00"), texts(list.weeks));
        assertEquals(11, list.lastPassedWeek); // "Weeks 1-11 have passed"
        assertEquals(3, DateHelper.RecurringWeeks.ticked(list.weeks).size());
    }

    /** Same day at 9:30 PM: today's 10:00 PM class has not started, so Week 11 is still there. */
    @Test
    public void pastWeeksHidden_todayStillIncluded() {
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 12, 7, 22, 0), myt(2026, 12, 7, 23, 0), myt(2026, 12, 7, 21, 30), null);
        assertEquals("W11 Mon 7 Dec 2026 22:00-23:00", text(list.weeks.get(0)));
        assertEquals(5, list.weeks.size());
        assertEquals(10, list.lastPassedWeek); // "Weeks 1-10 have passed"
    }

    /**
     * Same day at 10:30 PM: the 10:00-11:00 PM class is running now, so Week 11 is still shown
     * (a lecturer can set up the weekly class at the start of today's class).
     */
    @Test
    public void pastWeeksHidden_todayClassRunning_stillIncluded() {
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 12, 7, 22, 0), myt(2026, 12, 7, 23, 0), myt(2026, 12, 7, 22, 30), null);
        assertEquals("W11 Mon 7 Dec 2026 22:00-23:00", text(list.weeks.get(0)));
        assertEquals(5, list.weeks.size());
        assertEquals(10, list.lastPassedWeek);
    }

    /** A first class date later than today: the list starts at that date's week. */
    @Test
    public void laterFirstDate_startsAtThatWeek() {
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 12, 28, 10, 0), myt(2026, 12, 28, 12, 0), myt(2026, 12, 15, 9, 0), null);
        assertEquals(Arrays.asList(
                "W13 Mon 28 Dec 2026 10:00-12:00",
                "W14 Mon 4 Jan 2027 10:00-12:00"), texts(list.weeks));
        assertEquals(12, list.lastPassedWeek); // Only weeks that really ended count as passed
    }

    /** After the last lecture week there is nothing left to tick. */
    @Test
    public void semesterOver_noRows() {
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2027, 1, 11, 10, 0), myt(2027, 1, 11, 12, 0), myt(2027, 1, 11, 9, 0), null);
        assertTrue(list.weeks.isEmpty());
        assertEquals(14, list.lastPassedWeek);
    }

    // ------------------------------------------------------------------ Edit

    @Test
    public void editOneWeek_keptAfterRebuild() {
        List<DateHelper.RecurringWeeks.Week> weeks = mondaySept().weeks;
        // Week 7 (Mon 9 Nov 2026) -> Wed 11 Nov 2026, 14:00-16:00
        DateHelper.RecurringWeeks.edit(weeks, 7, myt(2026, 11, 11, 14, 0), myt(2026, 11, 11, 16, 0));
        weeks.get(7).ticked = false; // Week 8 unticked

        List<DateHelper.RecurringWeeks.Week> again = DateHelper.RecurringWeeks.build(sept2026(),
                myt(2026, 9, 28, 10, 0), myt(2026, 9, 28, 12, 0), myt(2026, 9, 1, 8, 0), weeks).weeks;
        assertEquals("W7 Wed 11 Nov 2026 14:00-16:00", text(again.get(6)));
        assertTrue(again.get(6).changed);
        assertFalse(again.get(7).ticked);
        assertTrue(again.get(12).isBreak); // The break row stays a break row
        assertFalse(again.get(13).changed);
        assertEquals(13, DateHelper.RecurringWeeks.ticked(again).size());
    }

    // ------------------------------------------------------ March 2027 semester (20272)

    @Test
    public void march2027_weekNumbersFollowTheUiTMCalendar() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(march2027(),
                myt(2027, 3, 15, 10, 0), myt(2027, 3, 15, 12, 0), myt(2027, 3, 1, 8, 0), null).weeks;
        assertEquals(15, weeks.size());
        assertEquals("W1 Mon 15 Mar 2027 10:00-12:00", text(weeks.get(0)));  // Week 1 of 20272
        assertEquals("W11 Mon 24 May 2027 10:00-12:00", text(weeks.get(10)));
        assertEquals("BREAK Mon 31 May 2027 10:00-12:00", text(weeks.get(11))); // 31 May = break
        assertEquals("W12 Mon 7 Jun 2027 10:00-12:00", text(weeks.get(12)));  // 7 Jun = Week 12
        assertEquals("W14 Mon 21 Jun 2027 10:00-12:00", text(weeks.get(14)));
        // The last class is inside the lecture period, which ends Sun 27 Jun 2027
        assertTrue(weeks.get(14).end < myt(2027, 6, 28, 0, 0));
        assertEquals(14, DateHelper.RecurringWeeks.ticked(weeks).size());
    }

    /** A Sunday class: Sun 30 May is in Week 11 but is the first day of the break, so unticked. */
    @Test
    public void march2027_sundayClassOnFirstBreakDay_unticked() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(march2027(),
                myt(2027, 3, 21, 10, 0), myt(2027, 3, 21, 12, 0), myt(2027, 3, 1, 8, 0), null).weeks;
        assertEquals("W11 Sun 30 May 2027 10:00-12:00", text(weeks.get(10)));
        assertFalse(weeks.get(10).ticked);
        assertEquals("BREAK Sun 6 Jun 2027 10:00-12:00", text(weeks.get(11)));
        assertEquals("W12 Sun 13 Jun 2027 10:00-12:00", text(weeks.get(12)));
    }

    // ------------------------------------------------------- which semester / codes

    @Test
    public void containsToday() {
        assertTrue(DateHelper.RecurringWeeks.contains(sept2026(), myt(2026, 12, 7, 22, 30)));
        assertTrue(DateHelper.RecurringWeeks.contains(sept2026(), myt(2027, 1, 10, 23, 0)));
        assertFalse(DateHelper.RecurringWeeks.contains(sept2026(), myt(2027, 1, 11, 0, 0)));
        assertFalse(DateHelper.RecurringWeeks.contains(sept2026(), myt(2026, 9, 27, 12, 0)));
        assertTrue(DateHelper.RecurringWeeks.contains(march2027(), myt(2027, 3, 15, 0, 0)));
        assertFalse(DateHelper.RecurringWeeks.contains(march2027(), myt(2027, 6, 28, 0, 0)));
    }

    @Test
    public void badDates_notUsable() {
        Semester sem = sept2026();
        sem.week1Monday = "28/09/2026";
        assertFalse(DateHelper.RecurringWeeks.isUsable(sem));
        assertFalse(DateHelper.RecurringWeeks.isUsable(null));
        assertTrue(DateHelper.RecurringWeeks.isUsable(sept2026()));
    }

    @Test
    public void savedLabelToSemesterCode() {
        assertEquals("20264", DateHelper.SemesterUtil.codeOf("September 2026 – February 2027"));
        assertEquals("20264", DateHelper.SemesterUtil.codeOf("September 2026 - February 2027"));
        assertEquals("20272", DateHelper.SemesterUtil.codeOf("March–August 2027"));
        assertEquals("20272", DateHelper.SemesterUtil.codeOf("March - July 2027"));
        assertEquals("20264", DateHelper.SemesterUtil.codeOf("20264"));
        assertNull(DateHelper.SemesterUtil.codeOf("no year"));
        assertNull(DateHelper.SemesterUtil.codeOf(null));
    }
}
