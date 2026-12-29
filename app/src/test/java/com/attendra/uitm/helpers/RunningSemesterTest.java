package com.attendra.uitm.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.attendra.uitm.model.Semester;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The semester banner on the Classes page. The end dates here are made-up test values, not the
 * real UiTM dates.
 */
public class RunningSemesterTest {

    private static final String TODO = "TODO-FILL-IN yyyy-MM-dd";

    private static Semester semester(String code, String label, String week1, String endDate) {
        Semester sem = new Semester();
        sem.code = code;
        sem.label = label;
        sem.week1Monday = week1;
        sem.lectureWeeks = 14;
        sem.endDate = endDate;
        return sem;
    }

    /** Both semesters, the later one first (the node is kept in a map, so any order can come). */
    private static List<Semester> both(String end20264, String end20272) {
        return Arrays.asList(
                semester("20272", "March - July 2027", "2027-03-15", end20272),
                semester("20264", "September 2026 - February 2027", "2026-09-28", end20264));
    }

    /** The semester code at 23:59 or 00:00 of a day. */
    private static String at(List<Semester> list, String day, boolean lastMinute) {
        long time = DateHelper.RecurringWeeks.parseDay(day);
        if (lastMinute) time += (24 * 60 - 1) * 60_000L;
        return DateHelper.SemesterUtil.runningOn(list, time).code;
    }

    @Test
    public void switchesOnTheDayAfterTheEndDate() {
        List<Semester> list = both("2027-02-07", TODO);
        assertEquals("20264", at(list, "2026-12-28", false));
        assertEquals("20264", at(list, "2027-02-07", true));
        assertEquals("20272", at(list, "2027-02-08", false));
        assertEquals("20272", at(list, "2028-01-01", false)); // the last one stays
    }

    @Test
    public void endDateNotFilledIn_switchesOnTheNextWeek1() {
        for (String missing : new String[]{TODO, null, ""}) {
            List<Semester> list = both(missing, missing);
            assertEquals("20264", at(list, "2026-12-28", false));
            assertEquals("20264", at(list, "2027-03-14", true));
            assertEquals("20272", at(list, "2027-03-15", false));
        }
    }

    @Test
    public void monthsComeFromTheDates() {
        List<Semester> list = both("2027-02-07", "2027-07-25");
        assertEquals("September 2026 – February 2027", DateHelper.SemesterUtil.monthsOf(list.get(1)));
        assertEquals("March – July 2027", DateHelper.SemesterUtil.monthsOf(list.get(0)));
    }

    @Test
    public void endDateNotFilledIn_monthsComeFromTheLabel() {
        List<Semester> list = both(TODO, TODO);
        assertEquals("September 2026 – February 2027", DateHelper.SemesterUtil.monthsOf(list.get(1)));
        assertEquals("March – July 2027", DateHelper.SemesterUtil.monthsOf(list.get(0)));
    }

    @Test
    public void noSemesters_nothingToShow() {
        assertNull(DateHelper.SemesterUtil.runningOn(Collections.<Semester>emptyList(), 0));
        assertNull(DateHelper.SemesterUtil.monthsOf(null));
    }

    private static String session(List<Semester> list, String day) {
        return DateHelper.SemesterUtil.codeForSession(list, DateHelper.RecurringWeeks.parseDay(day));
    }

    private static String current(List<Semester> list, String day) {
        return DateHelper.SemesterUtil.currentCode(list, DateHelper.RecurringWeeks.parseDay(day));
    }

    @Test
    public void sessionsCountForTheirSemesterUntilTheNextWeek1() {
        for (String end : new String[]{TODO, "2027-02-07"}) {
            List<Semester> list = both(end, TODO);
            assertEquals("20264", session(list, "2026-12-28"));
            assertEquals("20264", session(list, "2027-01-15")); // exam weeks
            assertEquals("20264", session(list, "2027-03-14")); // semester break
            assertEquals("20272", session(list, "2027-03-15"));
            assertEquals("20262", session(list, "2026-05-01")); // before the calendar: the month
            assertEquals("20274", session(list, "2027-09-20")); // after the calendar: the month
        }
    }

    @Test
    public void currentSemesterIsTheOneInTheBanner() {
        List<Semester> list = both("2027-02-07", TODO);
        assertEquals("20264", current(list, "2027-02-07"));
        assertEquals("20272", current(list, "2027-02-08"));
        assertEquals("20264", current(both(TODO, TODO), "2027-03-14"));
        assertEquals("20274", current(list, "2027-09-20"));
        assertEquals("20264", current(Collections.<Semester>emptyList(), "2026-12-28"));
    }

    @Test
    public void nextSemesterAndItsLabel() {
        List<Semester> list = both(TODO, TODO);
        assertEquals("20272", DateHelper.SemesterUtil.nextCode("20264"));
        assertEquals("20274", DateHelper.SemesterUtil.nextCode("20272"));
        assertEquals("March – July 2027", DateHelper.SemesterUtil.labelOf(list, "20272"));
        assertEquals("September 2027 – February 2028", DateHelper.SemesterUtil.labelOf(list, "20274"));
        assertEquals("20272", DateHelper.SemesterUtil.codeOf(
                DateHelper.SemesterUtil.labelOf(list, "20272")));
    }

    @Test
    public void afterWeek14_noLectureWeeksLeft() {
        Semester sept = both(TODO, TODO).get(1);
        long start = DateHelper.RecurringWeeks.parseDay("2027-01-15") + 10 * 3_600_000L;
        DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sept, start,
                start + 3_600_000L, start, null);
        assertEquals(0, list.weeks.size());
        assertEquals(14, list.lastPassedWeek);
    }
}
