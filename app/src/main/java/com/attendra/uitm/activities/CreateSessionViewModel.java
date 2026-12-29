package com.attendra.uitm.activities;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.ClassHelper;
import com.attendra.uitm.model.Building;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.model.Semester;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.model.TeachingAssignment;
import com.attendra.uitm.model.Venue;
import com.attendra.uitm.helpers.DateHelper;
import com.google.firebase.database.DataSnapshot;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Everything the Create Session wizard needs, kept across the 5 steps and across screen rotation.
 */
public class CreateSessionViewModel extends ViewModel {

    /** One row of teachingAssignments/{uid}. */
    public static final class Assignment {
        public final String courseId;
        public final String groupId;
        /** The code of the class's semester, e.g. "20264". */
        public final String semesterCode;

        Assignment(String courseId, String groupId, String semesterCode) {
            this.courseId = courseId;
            this.groupId = groupId;
            this.semesterCode = semesterCode;
        }
    }

    public enum LoadState { LOADING, READY, ERROR }

    public static final int RADIUS_MIN = 30;
    public static final int RADIUS_MAX = 150;
    public static final int RADIUS_DEFAULT = 60;
    /** Map start point when nothing else is known: UiTM Shah Alam main campus. */
    public static final double DEFAULT_LAT = 3.0698;
    public static final double DEFAULT_LNG = 101.5037;

    private final MutableLiveData<LoadState> loadState = new MutableLiveData<>(LoadState.LOADING);
    private String loadError;

    // What the lecturer is allowed to pick
    public final List<Assignment> assignments = new ArrayList<>();
    public final List<String> advisedClubs = new ArrayList<>();
    /** Building ID → building, sorted by ID (CS1, CS2). */
    public final Map<String, Building> buildings = new LinkedHashMap<>();

    // ------------------------------------------------------------ the draft
    public String uid;
    public String type;
    public String title = "";
    /** True once the lecturer typed a title, so we stop suggesting one. */
    public boolean titleEdited;
    public String courseId;
    public final TreeSet<String> groups = new TreeSet<>();
    /** The semester of the chosen class(es): one session never mixes two semesters. */
    public String semesterCode;
    public String clubId;
    /** Club only: true = inside the faculty (room), false = outside (map pin). */
    public boolean clubInside = true;
    public String building;
    public String venueId;
    public Double pinLat;
    public Double pinLng;
    /** Pin mode: full name of the place picked in search (null if none was picked). */
    public String placeName;
    public int radius = RADIUS_DEFAULT;
    /** Midnight of the chosen day. */
    public long day;
    /** True once the lecturer picked a date, so we stop suggesting one. */
    public boolean dayPicked;
    /** Minutes after midnight. */
    public int startMinute;
    public int endMinute;
    public int lateMinutes = 15; // default: late 15 minutes after the start
    /** "Repeat weekly" on the Time step. */
    public boolean repeatWeekly;
    /**
     * One row per future week: ticked or not, and its own date and time after [Edit]. Break weeks
     * are rows too (no number, never ticked).
     */
    public List<DateHelper.RecurringWeeks.Week> weeks = new ArrayList<>();
    /** For "Weeks 1-10 have passed": 10. 0 = none passed (or no semester dates). */
    public int lastPassedWeek;
    /** Live eligible-student count from the Participants step, for the Review step. */
    public int eligibleCount;

    public CreateSessionViewModel() {
        // Default time: today, opening now (rounded down to 5 min), closing 1 hour later.
        Calendar c = Calendar.getInstance();
        int nowMinute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        startMinute = nowMinute - nowMinute % 5;
        endMinute = Math.min(startMinute + 60, 24 * 60 - 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        day = c.getTimeInMillis();
    }

    /** Loading, ready or error. */
    public LiveData<LoadState> getLoadState() {
        return loadState;
    }

    /** Why the data did not load. */
    public String getLoadError() {
        return loadError;
    }

    /** Reads seed data, teachingAssignments, clubAdvisors and buildings once. */
    public void load(String lecturerUid) {
        if (loadState.getValue() == LoadState.READY || uid != null) return;
        uid = lecturerUid;
        ClassHelper.SeedCache.load(new Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                loadAssignments();
            }

            @Override
            public void onError(String message) {
                fail(message);
            }
        });
    }

    /** Loads the lecturer's classes, then the clubs. */
    private void loadAssignments() {
        FirebaseHelper.Db.readOnce(ClassHelper.Teaching.ref(uid), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                // This semester's classes and next semester's can have sessions.
                for (TeachingAssignment a : ClassHelper.Teaching.open(ClassHelper.Teaching.parse(snapshot))) {
                    assignments.add(new Assignment(a.courseId, a.groupId,
                            ClassHelper.SeedCache.codeOf(a.semester)));
                }
                Collections.sort(assignments, new Comparator<Assignment>() {
                    @Override
                    public int compare(Assignment a, Assignment b) {
                        return a.semesterCode.compareTo(b.semesterCode); // This semester first
                    }
                });
                loadClubs();
            }

            @Override
            public void onError(String message) {
                fail(message);
            }
        });
    }

    /** Loads the clubs the lecturer advises, then the buildings. */
    private void loadClubs() {
        String role = Registration.ROLE_LECTURER;
        FirebaseHelper.Db.readOnce(FirebaseHelper.User.clubsQuery(uid, role), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                advisedClubs.addAll(FirebaseHelper.User.clubIds(snapshot, uid, role));
                loadBuildings();
            }

            @Override
            public void onError(String message) {
                fail(message);
            }
        });
    }

    /** Loads the buildings, then the data is ready. */
    private void loadBuildings() {
        FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("buildings"), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                for (DataSnapshot b : snapshot.getChildren()) {
                    Building building = b.getValue(Building.class);
                    if (building != null) {
                        building.id = b.getKey();
                        buildings.put(building.id, building);
                    }
                }
                // Programmes (sulamCourse, sulamPart) and groups come with SeedCache.
                loadState.setValue(LoadState.READY);
            }

            @Override
            public void onError(String message) {
                fail(message);
            }
        });
    }

    /** Remembers why loading failed. */
    private void fail(String message) {
        loadError = message;
        loadState.setValue(LoadState.ERROR);
    }

    // ---------------------------------------------------------- rules / helpers

    /** True if this session type was chosen. */
    public boolean isType(String t) {
        return t.equals(type);
    }

    /** Picking a new type clears the choices that depend on it. */
    public void setType(String newType) {
        if (newType.equals(type)) return;
        type = newType;
        courseId = null;
        groups.clear();
        semesterCode = null;
        clubId = null;
        if (!titleEdited) {
            title = "";
        }
    }

    /**
     * Test and SULAM allow several groups of one course (a combined test, or a SULAM activity for
     * CDCS2406A, B and C together).
     */
    public boolean multiGroup() {
        return isType(Session.TYPE_TEST) || isType(Session.TYPE_SULAM);
    }

    /** SULAM, or a Club meeting held outside: the geofence is a map pin. */
    public boolean usesPin() {
        return isType(Session.TYPE_SULAM) || (isType(Session.TYPE_CLUB) && !clubInside);
    }

    /** The courses the lecturer teaches, one row per course and semester, in order (Test step). */
    public List<Assignment> courses() {
        List<Assignment> list = new ArrayList<>();
        for (Assignment a : assignments) {
            boolean listed = false;
            for (Assignment b : list) {
                if (b.courseId.equals(a.courseId) && b.semesterCode.equals(a.semesterCode)) {
                    listed = true;
                }
            }
            if (!listed) {
                list.add(a);
            }
        }
        return list;
    }

    /**
     * The programme's SULAM course (programmes/{code}/sulamCourse, e.g. CS240 → ICT652), or, while
     * that is still "TBC", every course in the SULAM part.
     */
    public boolean isSulamCourse(String courseId) {
        return ClassHelper.SeedCache.isSulamCourse(courseId);
    }

    /**
     * Groups of a SULAM course's part that the lecturer has NOT added in Teaching Classes, e.g.
     * [CDCS2406C] when only A and B were added.
     */
    public List<String> missingGroupsFor(String courseId) {
        Course course = ClassHelper.SeedCache.course(courseId);
        List<String> missing = new ArrayList<>();
        if (course == null) return missing;
        List<String> mine = new ArrayList<>();
        for (Assignment a : assignments) {
            if (a.courseId.equals(courseId)) {
                mine.add(a.groupId);
            }
        }
        for (String g : ClassHelper.SeedCache.groupIdsFor(course.programme, course.part)) {
            if (!mine.contains(g)) {
                missing.add(g);
            }
        }
        return missing;
    }

    /** Every assigned class (course + group) the lecturer may use for SULAM. */
    public List<Assignment> sulamClasses() {
        List<Assignment> list = new ArrayList<>();
        for (Assignment a : assignments) {
            if (isSulamCourse(a.courseId)) {
                list.add(a);
            }
        }
        return list;
    }

    /** The lecturer's groups for one course in one semester. */
    public List<String> groupsFor(String course, String semester) {
        List<String> list = new ArrayList<>();
        for (Assignment a : assignments) {
            if (a.courseId.equals(course) && a.semesterCode.equals(semester)) {
                list.add(a.groupId);
            }
        }
        return list;
    }

    /** Is the Participants step complete? */
    public boolean whoValid() {
        if (title.trim().isEmpty()) return false;
        if (isType(Session.TYPE_CLUB)) return clubId != null;
        return courseId != null && !groups.isEmpty();
    }

    /** The chosen building, or null. */
    @Nullable
    public Building selectedBuilding() {
        if (building == null) {
            return null;
        }
        return buildings.get(building);
    }

    /** Rooms of a building, sorted by `order`. */
    public List<Venue> roomsIn(String buildingId) {
        List<Venue> rooms = new ArrayList<>();
        for (Venue v : ClassHelper.SeedCache.venuesIn(buildingId)) {
            rooms.add(v);
        }
        Collections.sort(rooms, new Comparator<Venue>() {
            @Override
            public int compare(Venue a, Venue b) {
                return Integer.compare(a.order, b.order);
            }
        });
        return rooms;
    }

    /** Is the Venue step complete (including a building that has a location)? */
    public boolean whereValid() {
        if (usesPin()) return pinLat != null && pinLng != null;
        Building b = selectedBuilding();
        return b != null && b.hasLocation() && venueId != null;
    }

    /** Start of the session in milliseconds. */
    public long startTime() {
        return day + startMinute * 60_000L;
    }

    /** End of the session in milliseconds. */
    public long endTime() {
        return day + endMinute * 60_000L;
    }

    /**
     * The UiTM semester of this session, or null if its dates are not set:
     * a class, test or SULAM uses the semester of the chosen teaching class;
     * a club session uses the semester running on the chosen date.
     */
    @Nullable
    public Semester semester() {
        // SECTION 1: club session (no class): the semester of the chosen date. After Week 14 it is
        // still that semester, with no lecture weeks left.
        if (isType(Session.TYPE_CLUB)) {
            return ClassHelper.SeedCache.runningSemester(startTime());
        }
        // SECTION 2: the semester of the chosen class, e.g. "20264"
        return ClassHelper.SeedCache.semester(semesterCode);
    }

    /**
     * Until the lecturer picks a date: today, or the Monday of Week 1 for a class of next semester.
     */
    public void suggestDay() {
        if (dayPicked) return;
        long now = System.currentTimeMillis();
        day = DateHelper.Formats.startOfDay(now);
        Semester sem = semester();
        if (!isType(Session.TYPE_CLUB) && sem != null
                && sem.code.compareTo(ClassHelper.SeedCache.codeForSession(now)) > 0) {
            day = DateHelper.RecurringWeeks.parseDay(sem.week1Monday);
        }
    }

    /**
     * Builds the week rows again. With semester dates: the UiTM weeks from the chosen day of the
     * week and times, future weeks only. Without: Week 1 = the chosen date, 14 weeks.
     */
    public void refreshWeeks() {
        Semester sem = semester();
        if (sem != null) {
            DateHelper.RecurringWeeks.SemesterWeeks list = DateHelper.RecurringWeeks.build(sem,
                    startTime(), endTime(), System.currentTimeMillis(), weeks);
            weeks = list.weeks;
            lastPassedWeek = list.lastPassedWeek;
        } else {
            weeks = DateHelper.RecurringWeeks.build(startTime(), endTime(),
                    DateHelper.RecurringWeeks.DEFAULT_WEEKS, weeks);
            lastPassedWeek = 0;
        }
    }

    /** The ticked weeks: one session each (call refreshWeeks() first after a change). */
    public List<DateHelper.RecurringWeeks.Week> tickedWeeks() {
        return DateHelper.RecurringWeeks.ticked(weeks);
    }

    /** Check-ins after this time are Late, for one week. */
    public long lateAfterIn(DateHelper.RecurringWeeks.Week w) {
        return w.start + lateMinutes * 60_000L;
    }

    /** Check-ins after this time are Late. */
    public long lateAfterTime() {
        return startTime() + lateMinutes * 60_000L;
    }

    /** Builds the Session to write. */
    public Session toSession() {
        Session s = new Session();
        s.lecturerUid = uid;
        s.type = type;
        s.title = title.trim();
        if (isType(Session.TYPE_CLUB)) {
            s.clubId = clubId;
        } else {
            s.courseId = courseId;
            s.groups = new HashMap<>();
            for (String g : groups) {
                s.groups.put(g, true);
            }
        }
        if (usesPin()) {
            s.where = "pin";
            s.lat = pinLat;
            s.lng = pinLng;
            s.placeName = placeName;
        } else {
            Building b = selectedBuilding();
            s.where = "building";
            s.building = building;
            s.venueId = venueId;
            // GPS can't tell rooms apart, so the geofence is the building.
            s.lat = b.lat;
            s.lng = b.lng;
        }
        s.radius = radius;
        s.start = startTime();
        s.end = endTime();
        s.lateAfter = lateAfterTime();
        s.status = Session.STATUS_OPEN;
        // Weekly sessions: the semester code and its number of lecture weeks ("Week 12 of 14")
        Semester sem = semester();
        if (repeatWeekly && sem != null) {
            s.semesterId = sem.code;
            s.weekTotal = Math.min(sem.lectureWeeks, DateHelper.RecurringWeeks.MAX_WEEKS);
        }
        return s;
    }
}
