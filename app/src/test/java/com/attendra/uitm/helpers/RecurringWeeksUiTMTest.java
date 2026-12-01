package com.attendra.uitm.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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
 * Week list maths checked against the UiTM Academic Calendar 2026/2027 (Shah Alam).
 * Sept 2026 semester: lectures 28 Sep - 20 Dec, break 21 - 27 Dec, lectures 28 Dec - 10 Jan 2027.
 * Mar 2027 semester: lectures 15 Mar - 29 May (Aidil Adha 17-18 May), break 30 May - 6 Jun,
 * lectures 7 - 27 Jun 2027.
 * All times are Malaysia time (UTC+8), like the phones the app runs on.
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

    /** "Mon 28 Sep 2026 10:00-12:00" in Malaysia time. */
    private static String text(DateHelper.RecurringWeeks.Week w) {
        SimpleDateFormat day = new SimpleDateFormat("EEE d MMM yyyy HH:mm", Locale.ENGLISH);
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
        day.setTimeZone(MYT);
        time.setTimeZone(MYT);
        return day.format(w.start) + "-" + time.format(w.end);
    }

    private static List<String> texts(List<DateHelper.RecurringWeeks.Week> weeks) {
        List<String> list = new ArrayList<>();
        for (DateHelper.RecurringWeeks.Week w : weeks) {
            list.add(text(w));
        }
        return list;
    }

    /** Unticks rows by their row number (1 = Week 1). */
    private static void untick(List<DateHelper.RecurringWeeks.Week> weeks, int... rows) {
        for (int row : rows) {
            weeks.get(row - 1).ticked = false;
        }
    }

    /** T1 setup: Monday class, Week 1 = Mon 28 Sep 2026, 15 weeks, 10:00-12:00, row 13 off. */
    private static List<DateHelper.RecurringWeeks.Week> t1() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(
                myt(2026, 9, 28, 10, 0), myt(2026, 9, 28, 12, 0), 15, null);
        untick(weeks, 13);
        return weeks;
    }

    // ---------------------------------------------------------------------- T1

    @Test
    public void t1_mondayClass_sept2026_breakWeekSkipped() {
        List<DateHelper.RecurringWeeks.Week> weeks = t1();

        // Every row, in order (row 13 is still in the list, but unticked)
        assertEquals(Arrays.asList(
                "Mon 28 Sep 2026 10:00-12:00", "Mon 5 Oct 2026 10:00-12:00",
                "Mon 12 Oct 2026 10:00-12:00", "Mon 19 Oct 2026 10:00-12:00",
                "Mon 26 Oct 2026 10:00-12:00", "Mon 2 Nov 2026 10:00-12:00",
                "Mon 9 Nov 2026 10:00-12:00", "Mon 16 Nov 2026 10:00-12:00",
                "Mon 23 Nov 2026 10:00-12:00", "Mon 30 Nov 2026 10:00-12:00",
                "Mon 7 Dec 2026 10:00-12:00", "Mon 14 Dec 2026 10:00-12:00",
                "Mon 21 Dec 2026 10:00-12:00", "Mon 28 Dec 2026 10:00-12:00",
                "Mon 4 Jan 2027 10:00-12:00"), texts(weeks));
        assertFalse(weeks.get(12).ticked); // 21 Dec = mid-sem break

        // 14 sessions: first 28 Sep 2026, last Mon 4 Jan 2027, none on 21 Dec 2026
        List<DateHelper.RecurringWeeks.Week> sessions = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(14, sessions.size());
        assertEquals("Mon 28 Sep 2026 10:00-12:00", text(sessions.get(0)));
        assertEquals("Mon 4 Jan 2027 10:00-12:00", text(sessions.get(13)));
        assertFalse(texts(sessions).contains("Mon 21 Dec 2026 10:00-12:00"));

        // The year changes to 2027 correctly, and every session is 10:00-12:00 Malaysia time
        Calendar c = Calendar.getInstance(MYT);
        for (DateHelper.RecurringWeeks.Week w : sessions) {
            c.setTimeInMillis(w.start);
            assertEquals(Calendar.MONDAY, c.get(Calendar.DAY_OF_WEEK));
            assertEquals(10, c.get(Calendar.HOUR_OF_DAY));
            assertEquals(0, c.get(Calendar.MINUTE));
            assertEquals(2 * 60 * 60 * 1000L, w.end - w.start);
        }
        c.setTimeInMillis(sessions.get(13).start);
        assertEquals(2027, c.get(Calendar.YEAR));
        // 10:00 Malaysia = 02:00 UTC (UTC+8, no daylight saving)
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(sessions.get(13).start);
        assertEquals(2, utc.get(Calendar.HOUR_OF_DAY));

        // The review text the lecturer sees
        assertEquals("1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 15",
                DateHelper.RecurringWeeks.numbers(sessions));
        assertEquals(Arrays.asList(13), DateHelper.RecurringWeeks.skipped(weeks));
    }

    // ---------------------------------------------------------------------- T2

    @Test
    public void t2_fridayClass_sept2026_christmasAndNewYearSkipped() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(
                myt(2026, 10, 2, 10, 0), myt(2026, 10, 2, 12, 0), 15, null);
        assertEquals("Fri 25 Dec 2026 10:00-12:00", text(weeks.get(12)));
        assertEquals("Fri 1 Jan 2027 10:00-12:00", text(weeks.get(13)));
        untick(weeks, 13, 14);

        List<DateHelper.RecurringWeeks.Week> sessions = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(13, sessions.size());
        assertEquals("Fri 2 Oct 2026 10:00-12:00", text(sessions.get(0)));
        assertEquals("Fri 8 Jan 2027 10:00-12:00", text(sessions.get(12)));
        // Still inside the lecture period, which ends Sun 10 Jan 2027
        assertTrue(sessions.get(12).end < myt(2027, 1, 11, 0, 0));
        assertFalse(texts(sessions).contains("Fri 25 Dec 2026 10:00-12:00"));
        assertFalse(texts(sessions).contains("Fri 1 Jan 2027 10:00-12:00"));
    }

    // ---------------------------------------------------------------------- T3

    @Test
    public void t3_editOneWeek_onlyThatRowChanges() {
        List<String> original = texts(t1());

        List<DateHelper.RecurringWeeks.Week> weeks = t1();
        // Row 7 (Mon 9 Nov 2026) -> Wed 11 Nov 2026, 14:00-16:00
        DateHelper.RecurringWeeks.edit(weeks, 7, myt(2026, 11, 11, 14, 0), myt(2026, 11, 11, 16, 0));

        assertEquals("Wed 11 Nov 2026 14:00-16:00", text(weeks.get(6)));
        assertTrue(weeks.get(6).changed); // The row shows "(changed)"
        for (int i = 0; i < weeks.size(); i++) {
            if (i == 6) continue;
            assertEquals("row " + (i + 1), original.get(i), text(weeks.get(i)));
            assertFalse("row " + (i + 1), weeks.get(i).changed);
        }
        assertFalse(weeks.get(12).ticked); // The break week is still unticked
        assertEquals(14, DateHelper.RecurringWeeks.ticked(weeks).size());
    }

    // ---------------------------------------------------------------------- T4

    @Test
    public void t4_mondayClass_march2027_aidilAdhaAndBreakSkipped() {
        List<DateHelper.RecurringWeeks.Week> weeks = DateHelper.RecurringWeeks.build(
                myt(2027, 3, 15, 10, 0), myt(2027, 3, 15, 12, 0), 15, null);
        assertEquals("Mon 17 May 2027 10:00-12:00", text(weeks.get(9)));
        assertEquals("Mon 31 May 2027 10:00-12:00", text(weeks.get(11)));
        untick(weeks, 10, 12);

        List<DateHelper.RecurringWeeks.Week> sessions = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(13, sessions.size());
        assertEquals("Mon 15 Mar 2027 10:00-12:00", text(sessions.get(0)));
        assertEquals("Mon 21 Jun 2027 10:00-12:00", text(sessions.get(12)));
        assertFalse(texts(sessions).contains("Mon 17 May 2027 10:00-12:00"));
        assertFalse(texts(sessions).contains("Mon 31 May 2027 10:00-12:00"));
        // Last class is inside the lecture period, which ends Sun 27 Jun 2027
        assertTrue(sessions.get(12).end < myt(2027, 6, 28, 0, 0));
    }

    // ---------------------------------------------------------------------- T5

    @Test
    public void t5_numberOfWeeks_1And20Accepted() {
        long s = myt(2027, 3, 15, 10, 0);
        long e = myt(2027, 3, 15, 12, 0);
        assertEquals(1, DateHelper.RecurringWeeks.build(s, e, 1, null).size());
        assertEquals(20, DateHelper.RecurringWeeks.build(s, e, 20, null).size());
    }

    /**
     * 0 and 21 can't be chosen in the app (the spinner only offers 1 to 20). If code passes them
     * anyway, build() does NOT reject them with a message: it quietly uses 1 or 20.
     */
    @Test
    public void t5_numberOfWeeks_0And21AreClampedNotRejected() {
        long s = myt(2027, 3, 15, 10, 0);
        long e = myt(2027, 3, 15, 12, 0);
        assertEquals(1, DateHelper.RecurringWeeks.build(s, e, 0, null).size());
        assertEquals(20, DateHelper.RecurringWeeks.build(s, e, 21, null).size());
    }

    /** All rows unticked: no sessions. (The Time page then shows "Tick at least 1 week.") */
    @Test
    public void t5_allRowsUnticked_noSessions() {
        List<DateHelper.RecurringWeeks.Week> weeks = t1();
        for (DateHelper.RecurringWeeks.Week w : weeks) {
            w.ticked = false;
        }
        assertTrue(DateHelper.RecurringWeeks.ticked(weeks).isEmpty());
        assertEquals(15, DateHelper.RecurringWeeks.skipped(weeks).size());
    }

    // ---------------------------------------------------------------------- T6

    /**
     * REPORT ONLY: the app numbers ROWS, so the 28 Dec 2026 class is "Week 14" (and "of 15"),
     * while in UiTM terms it is lecture Week 13 (the break is not counted).
     */
    @Test
    public void t6_weekNumberOf28Dec2026_isRowNumber14() {
        List<DateHelper.RecurringWeeks.Week> weeks = t1();
        DateHelper.RecurringWeeks.Week dec28 = weeks.get(13);
        assertEquals("Mon 28 Dec 2026 10:00-12:00", text(dec28));
        assertEquals(14, dec28.weekNo); // UiTM lecture week would be 13
        assertEquals(15, weeks.size()); // saved as weekTotal: "Week 14 of 15"
    }
}
