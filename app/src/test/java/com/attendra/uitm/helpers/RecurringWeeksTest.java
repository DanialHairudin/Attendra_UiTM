package com.attendra.uitm.helpers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/**
 * The fallback week list of "Repeat weekly", used only when the semester dates are not set:
 * Week 1 date + N weeks, skipped weeks, one edited week. (Semester weeks: RecurringWeeksUiTMTest.)
 */
public class RecurringWeeksTest {

    /** Mon 12 Oct 2026 at hour:minute (local time). */
    private static long oct(int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.OCTOBER, day, hour, minute);
        return c.getTimeInMillis();
    }

    @Test
    public void week1DatePlusNWeeks() {
        List<DateHelper.RecurringWeeks.Week> weeks =
                DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 14, null);
        assertEquals(14, weeks.size());
        assertEquals(1, weeks.get(0).weekNo);
        assertEquals(oct(12, 10, 0), weeks.get(0).start);
        // Week 3 = two weeks later, same time
        assertEquals(oct(26, 10, 0), weeks.get(2).start);
        assertEquals(oct(26, 12, 0), weeks.get(2).end);
        // Week 14 = 13 weeks later: Mon 11 Jan 2027
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(weeks.get(13).start);
        assertEquals(2027, c.get(Calendar.YEAR));
        assertEquals(Calendar.JANUARY, c.get(Calendar.MONTH));
        assertEquals(11, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(10, c.get(Calendar.HOUR_OF_DAY));
        // All ticked by default
        assertEquals(14, DateHelper.RecurringWeeks.ticked(weeks).size());
    }

    @Test
    public void countStaysBetween1And20() {
        assertEquals(1, DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 0, null).size());
        assertEquals(20, DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 99, null).size());
    }

    @Test
    public void skippedWeeksKeepTheirNumbers() {
        List<DateHelper.RecurringWeeks.Week> weeks =
                DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 10, null);
        weeks.get(7).ticked = false; // Week 8: mid-semester break

        List<DateHelper.RecurringWeeks.Week> ticked = DateHelper.RecurringWeeks.ticked(weeks);
        assertEquals(9, ticked.size());
        assertEquals(7, ticked.get(6).weekNo);
        assertEquals(9, ticked.get(7).weekNo); // Still Week 9, not Week 8
        assertEquals(DateHelper.RecurringWeeks.addWeeks(oct(12, 10, 0), 8), ticked.get(7).start);
        assertEquals(Arrays.asList(8), DateHelper.RecurringWeeks.skipped(weeks));
        assertEquals("1, 2, 3, 4, 5, 6, 7, 9, 10", DateHelper.RecurringWeeks.numbers(ticked));
    }

    @Test
    public void oneEditedWeek() {
        List<DateHelper.RecurringWeeks.Week> weeks =
                DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 4, null);
        // Replacement class: Week 2 moves from Mon 19 Oct to Wed 21 Oct, 2-4 PM
        DateHelper.RecurringWeeks.edit(weeks, 2, oct(21, 14, 0), oct(21, 16, 0));

        assertTrue(weeks.get(1).changed);
        assertEquals(oct(21, 14, 0), weeks.get(1).start);
        assertEquals(oct(21, 16, 0), weeks.get(1).end);
        // The other weeks did not move
        assertFalse(weeks.get(2).changed);
        assertEquals(oct(26, 10, 0), weeks.get(2).start);

        // Rebuilding (e.g. 6 weeks instead of 4) keeps the edit and the ticks
        weeks.get(3).ticked = false;
        List<DateHelper.RecurringWeeks.Week> again =
                DateHelper.RecurringWeeks.build(oct(12, 10, 0), oct(12, 12, 0), 6, weeks);
        assertEquals(6, again.size());
        assertEquals(oct(21, 14, 0), again.get(1).start);
        assertTrue(again.get(1).changed);
        assertFalse(again.get(3).ticked);
        assertTrue(again.get(5).ticked);
    }
}
