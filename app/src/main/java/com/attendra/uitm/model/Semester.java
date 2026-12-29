package com.attendra.uitm.model;

import com.google.firebase.database.Exclude;

import java.util.ArrayList;
import java.util.List;

/**
 * One UiTM semester from the seed data, semesters/{code} (e.g. "20264"). Read-only in the app.
 * Dates are written "yyyy-MM-dd" and come from the UiTM Academic Calendar.
 */
public class Semester {

    /** One week (or more) with no lectures, e.g. the mid-semester break. */
    public static class BreakWeek {
        /** First day of the break, "2026-12-21". */
        public String start;
        /** Last day of the break, "2026-12-27". */
        public String end;
        /** "Mid-semester break". */
        public String label;

        public BreakWeek() {
        }
    }

    /** Node key, e.g. "20264". */
    @Exclude
    public String code;

    /** "September 2026 - February 2027". */
    public String label;
    /** Monday of Week 1, "2026-09-28". */
    public String week1Monday;
    /** Number of lecture weeks, e.g. 14 (break weeks not counted). */
    public int lectureWeeks;
    /**
     * Last day of the semester, "yyyy-MM-dd". Until the real date is filled in, the seed holds a
     * "TODO" text here, which counts as "not set" (see DateHelper.SemesterUtil.runningOn).
     */
    public String endDate;
    /** Read child by child in ClassHelper.SeedCache. */
    @Exclude
    public List<BreakWeek> breakWeeks = new ArrayList<>();

    public Semester() {
    }
}
