package com.attendra.uitm.helpers;

import androidx.annotation.Nullable;
import com.attendra.uitm.model.Club;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Group;
import com.attendra.uitm.model.Programme;
import com.attendra.uitm.model.Semester;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.model.TeachingAssignment;
import com.attendra.uitm.model.Venue;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ServerValue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Courses and classes: a lecturer's teaching classes (Teaching), the seed lists from the database (Seed) and the in-memory copy of the seed data (SeedCache).
 */
public final class ClassHelper {

    private ClassHelper() {
    }

    // ============================================================
    // SECTION: Teaching (was data/TeachingJava.java)
    // ============================================================

    /** A lecturer's teaching classes in teachingAssignments/{uid}. */
    public static final class Teaching {
    
        private Teaching() {
        }
    
        /** The lecturer's classes: teachingAssignments/{uid}. */
        public static DatabaseReference ref(String uid) {
            return FirebaseHelper.Db.root().child("teachingAssignments").child(uid);
        }
    
        /** Reads the children of teachingAssignments/{uid}, sorted by course then group. */
        public static List<TeachingAssignment> parse(DataSnapshot snapshot) {
            List<TeachingAssignment> list = new ArrayList<>();
            for (DataSnapshot a : snapshot.getChildren()) {
                TeachingAssignment item = new TeachingAssignment(
                        a.child("courseId").getValue(String.class),
                        a.child("groupId").getValue(String.class),
                        a.child("semester").getValue(String.class));
                item.createdAt = a.child("createdAt").getValue(Long.class);
                if (item.courseId == null || item.groupId == null) continue;
                list.add(item);
            }
            Collections.sort(list, new Comparator<TeachingAssignment>() {
                @Override
                public int compare(TeachingAssignment x, TeachingAssignment y) {
                    int byCourse = x.courseId.compareTo(y.courseId);
                    if (byCourse != 0) {
                        return byCourse;
                    }
                    return x.groupId.compareTo(y.groupId);
                }
            });
            return list;
        }
    
        /** Only the classes of the current semester (old ones without a semester count too). */
        public static List<TeachingAssignment> current(List<TeachingAssignment> all) {
            List<TeachingAssignment> list = new ArrayList<>();
            for (TeachingAssignment a : all) {
                if (SeedCache.isCurrent(a.semester)) {
                    list.add(a);
                }
            }
            return list;
        }

        /**
         * The classes a session can be created for: this semester (until the next Week 1, so exam
         * weeks and the break count too) and the next one.
         */
        public static List<TeachingAssignment> open(List<TeachingAssignment> all) {
            String now = SeedCache.codeForSession(System.currentTimeMillis());
            List<TeachingAssignment> list = new ArrayList<>();
            for (TeachingAssignment a : all) {
                if (SeedCache.codeOf(a.semester).compareTo(now) >= 0) {
                    list.add(a);
                }
            }
            return list;
        }
    
        // ============================================================
        // [CREATE] Add a class that the lecturer teaches
        // ============================================================
        /**
         * Saves one class per group, and removes {@code oldKey} in the same update (an edit; null when
         * adding).
         */
        public static void save(String uid, String semester, String courseId,
                                Collection<String> groupIds, @Nullable String oldKey,
                                @Nullable Long keepCreatedAt, Callback<Void> callback) {
            String base = "teachingAssignments/" + uid + "/";
            Map<String, Object> updates = new HashMap<>();
            if (oldKey != null) {
                updates.put(base + oldKey, null);
            }
            for (String groupId : groupIds) {
                String key = TeachingAssignment.key(courseId, groupId);
                Map<String, Object> value = new HashMap<>();
                value.put("courseId", courseId);
                value.put("groupId", groupId);
                value.put("semester", semester);
                // The rules allow createdAt = now only for a new key; an unchanged key must keep its
                // first value.
                boolean sameKey = key.equals(oldKey) && keepCreatedAt != null;
                if (sameKey) {
                    value.put("createdAt", keepCreatedAt);
                } else {
                    value.put("createdAt", ServerValue.TIMESTAMP);
                }
                updates.put(base + key, value);
            }
            FirebaseHelper.Db.write(updates, callback);
        }
    
        // ============================================================
        // [DELETE] Remove a class from the lecturer
        // ============================================================
        public static void remove(String uid, String key, Callback<Void> callback) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("teachingAssignments/" + uid + "/" + key, null);
            FirebaseHelper.Db.write(updates, callback);
        }
    
        // ============================================================
        // [READ] Check if the lecturer has a class to create sessions for
        // ============================================================
        /** True if the lecturer has at least one class this semester or next semester. */
        public static void hasOpen(String uid, Callback<Boolean> callback) {
            FirebaseHelper.Db.readOnce(ref(uid), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    callback.onSuccess(!open(parse(snapshot)).isEmpty());
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    }

    // ============================================================
    // SECTION: Seed (was data/SeedJava.java)
    // ============================================================

    /**
     * Reads the static seed lists (programmes, groups, clubs) that the admin imported from
     * seed/attendra_seed.json.
     */
    public static class Seed {
    
        // ============================================================
        // [READ] Get the list of programmes
        // ============================================================
        public void loadProgrammes(Callback<List<Programme>> callback) {
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("programmes"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    List<Programme> list = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Programme p = child.getValue(Programme.class);
                        if (p != null) {
                            if (p.code == null) {
                                p.code = child.getKey();
                            }
                            list.add(p);
                        }
                    }
                    callback.onSuccess(list);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [READ] Get the list of groups
        // ============================================================
        public void loadGroups(Callback<List<Group>> callback) {
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("groups"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    List<Group> list = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Group g = child.getValue(Group.class);
                        if (g != null) {
                            g.id = child.getKey();
                            list.add(g);
                        }
                    }
                    callback.onSuccess(list);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [READ] Get the list of clubs
        // ============================================================
        public void loadClubs(Callback<List<Club>> callback) {
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("clubs"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    List<Club> list = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Club c = child.getValue(Club.class);
                        if (c != null) {
                            c.id = child.getKey();
                            list.add(c);
                        }
                    }
                    callback.onSuccess(list);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    }

    // ============================================================
    // SECTION: SeedCache (was data/SeedCache.java)
    // ============================================================

    /**
     * Courses, venues, clubs, programmes, groups and semesters from the seed data, read once and
     * kept in memory.
     */
    public static final class SeedCache {
    
        /** SULAM is done in the final part (Part 6) unless a programme sets its own sulamPart. */
        public static final int DEFAULT_SULAM_PART = 6;
    
        private static final Map<String, Course> COURSES = new HashMap<>();
        private static final Map<String, Venue> VENUES = new HashMap<>();
        private static final Map<String, Club> CLUBS = new HashMap<>();
        private static final Map<String, Programme> PROGRAMMES = new HashMap<>();
        private static final List<Group> GROUPS = new ArrayList<>();
        /** Semester code ("20264") → its calendar dates. */
        private static final Map<String, Semester> SEMESTERS = new HashMap<>();
        private static boolean loaded;
    
        private SeedCache() {
        }
    
        /** True once the seed data was read. */
        public static boolean isLoaded() {
            return loaded;
        }

        /** Reads the three nodes once per app run. */
        public static void load(Callback<Void> callback) {
            if (loaded) {
                callback.onSuccess(null);
                return;
            }
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("courses"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot courses) {
                    for (DataSnapshot c : courses.getChildren()) {
                        Course course = c.getValue(Course.class);
                        if (course != null) {
                            course.id = c.getKey();
                            readPartsAndTracks(c, course);
                            COURSES.put(course.id, course);
                        }
                    }
                    loadVenues(callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /**
         * parts and tracks are read child by child. Asking for the whole parts map would get a list
         * back, since its keys ("2", "3", "5") look like array positions to Firebase.
         */
        private static void readPartsAndTracks(DataSnapshot c, Course course) {
            for (DataSnapshot p : c.child("parts").getChildren()) {
                if (!Boolean.TRUE.equals(p.getValue(Boolean.class))) continue;
                try {
                    course.parts.add(Integer.parseInt(p.getKey()));
                } catch (NumberFormatException ignored) {
                    // Not a part number, skip it
                }
            }
            for (DataSnapshot t : c.child("tracks").getChildren()) {
                Integer part = t.getValue(Integer.class);
                if (part != null) {
                    course.tracks.put(t.getKey(), part);
                }
            }
        }
    
        /** Loads the rooms, then the clubs. */
        private static void loadVenues(Callback<Void> callback) {
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("venues"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot venues) {
                    for (DataSnapshot v : venues.getChildren()) {
                        Venue venue = v.getValue(Venue.class);
                        if (venue != null) {
                            venue.id = v.getKey();
                            VENUES.put(venue.id, venue);
                        }
                    }
                    loadClubs(callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Loads the clubs, then the programmes. */
        private static void loadClubs(Callback<Void> callback) {
            new Seed().loadClubs(new Callback<List<Club>>() {
                @Override
                public void onSuccess(List<Club> clubs) {
                    for (Club club : clubs) {
                        CLUBS.put(club.id, club);
                    }
                    loadProgrammes(callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Loads the programmes, then the groups. */
        private static void loadProgrammes(Callback<Void> callback) {
            new Seed().loadProgrammes(new Callback<List<Programme>>() {
                @Override
                public void onSuccess(List<Programme> programmes) {
                    for (Programme p : programmes) {
                        PROGRAMMES.put(p.code, p);
                    }
                    loadGroups(callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Loads the groups, then the semesters. */
        private static void loadGroups(Callback<Void> callback) {
            new Seed().loadGroups(new Callback<List<Group>>() {
                @Override
                public void onSuccess(List<Group> groups) {
                    GROUPS.clear();
                    GROUPS.addAll(groups);
                    loadSemesters(callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /**
         * Loads the semester calendar (semesters/{code}). This is the last step. If it can't be read
         * (e.g. the node or its rule is not published yet), the app still works: "Repeat weekly"
         * then shows "Semester dates not set".
         */
        private static void loadSemesters(Callback<Void> callback) {
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("semesters"), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    SEMESTERS.clear();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        // STEP 1: label, week1Monday and lectureWeeks
                        Semester sem = child.getValue(Semester.class);
                        if (sem == null) continue;
                        sem.code = child.getKey();
                        // STEP 2: breakWeeks one by one (Firebase gives a JSON array back as a list)
                        for (DataSnapshot b : child.child("breakWeeks").getChildren()) {
                            Semester.BreakWeek br = b.getValue(Semester.BreakWeek.class);
                            if (br != null) {
                                sem.breakWeeks.add(br);
                            }
                        }
                        SEMESTERS.put(sem.code, sem);
                    }
                    loaded = true;
                    callback.onSuccess(null);
                }

                @Override
                public void onError(String message) {
                    loaded = true; // No semester dates: the old week list is used
                    callback.onSuccess(null);
                }
            });
        }

        /** One semester by its code ("20264"), or null if its dates are not set. */
        @Nullable
        public static Semester semester(@Nullable String code) {
            if (code == null) return null;
            Semester sem = SEMESTERS.get(code);
            if (!DateHelper.RecurringWeeks.isUsable(sem)) return null;
            return sem;
        }

        /** The semester to show at this time: the next one takes over when one ends. Or null. */
        @Nullable
        public static Semester runningSemester(long time) {
            return DateHelper.SemesterUtil.runningOn(SEMESTERS.values(), time);
        }

        /** The code of the current semester, e.g. "20264" (the same semester as the banner). */
        public static String currentCode() {
            return DateHelper.SemesterUtil.currentCode(SEMESTERS.values(), System.currentTimeMillis());
        }

        /** The code of the semester that a session at this time counts for. */
        public static String codeForSession(long time) {
            return DateHelper.SemesterUtil.codeForSession(SEMESTERS.values(), time);
        }

        /** The semester a session counts for: its saved code (weekly sessions), or its date. */
        public static String codeOf(Session s) {
            if (s.semesterId != null) return s.semesterId;
            return codeForSession(s.start);
        }

        /** The code of a class's saved semester. No semester (an old class) = the current one. */
        public static String codeOf(@Nullable String savedSemester) {
            String code = DateHelper.SemesterUtil.codeOf(savedSemester);
            if (code == null) return currentCode();
            return code;
        }

        /** "September 2026 – February 2027" for "20264". */
        public static String semesterLabel(String code) {
            return DateHelper.SemesterUtil.labelOf(SEMESTERS.values(), code);
        }

        /** True if a class saved with this semester is in the current semester. */
        public static boolean isCurrent(@Nullable String savedSemester) {
            return codeOf(savedSemester).equals(currentCode());
        }

        /** The semester whose dates contain this time (e.g. today), or null. */
        @Nullable
        public static Semester semesterOn(long time) {
            for (Semester sem : SEMESTERS.values()) {
                if (DateHelper.RecurringWeeks.contains(sem, time)) {
                    return sem;
                }
            }
            return null;
        }

        /** One programme by its code, or null. */
        @Nullable
        public static Programme programme(@Nullable String code) {
            if (code == null) {
                return null;
            }
            return PROGRAMMES.get(code);
        }
    
        /** One group by its ID, or null. */
        @Nullable
        public static Group group(@Nullable String id) {
            if (id == null) return null;
            for (Group g : GROUPS) {
                if (id.equals(g.id)) return g;
            }
            return null;
        }
    
        /** Group IDs of one programme and part, sorted (e.g. CDCS2406A, B, C). */
        public static List<String> groupIdsFor(String programme, int part) {
            List<String> ids = new ArrayList<>();
            for (Group g : GROUPS) {
                if (programme != null && programme.equals(g.programme) && g.part == part) {
                    ids.add(g.id);
                }
            }
            Collections.sort(ids);
            return ids;
        }
    
        /** Is this the programme's SULAM course? */
        public static boolean isSulamCourse(@Nullable String courseId) {
            Course course = course(courseId);
            if (course == null) return false;
            Programme p = programme(course.programme);
            if (p != null && p.hasSulamCourse()) {
                // A course code, or the course ID while the code is still TBC.
                return p.sulamCourse.equalsIgnoreCase(course.code) || p.sulamCourse.equals(course.id);
            }
            int part;
            if (p != null && p.sulamPart > 0) {
                part = p.sulamPart;
            } else {
                part = DEFAULT_SULAM_PART;
            }
            return course.part == part;
        }
    
        /** One course by its ID, or null. */
        @Nullable
        public static Course course(@Nullable String id) {
            if (id == null) {
                return null;
            }
            return COURSES.get(id);
        }
    
        /**
         * The courses a lecturer can teach in one programme and part, e.g. CS240 Part 5 (unsorted).
         * A course in several parts (CS259 ACC407 is in 2, 3 and 5) shows up in each of them.
         */
        public static List<Course> coursesFor(String programme, int part) {
            List<Course> list = new java.util.ArrayList<>();
            for (Course c : COURSES.values()) {
                if (programme != null && programme.equals(c.programme) && c.isTeachable() && c.inPart(part)) {
                    list.add(c);
                }
            }
            return list;
        }
    
        /** One room by its ID, or null. */
        @Nullable
        public static Venue venue(@Nullable String id) {
            if (id == null) {
                return null;
            }
            return VENUES.get(id);
        }
    
        /** Every room in one building (unsorted). */
        public static List<Venue> venuesIn(String buildingId) {
            List<Venue> list = new java.util.ArrayList<>();
            for (Venue v : VENUES.values()) {
                if (buildingId != null && buildingId.equals(v.building)) {
                    list.add(v);
                }
            }
            return list;
        }
    
        /** One club by its ID, or null. */
        @Nullable
        public static Club club(@Nullable String id) {
            if (id == null) {
                return null;
            }
            return CLUBS.get(id);
        }
    
        /** Every club, sorted by short name (My Clubs Page). */
        public static List<Club> allClubs() {
            List<Club> list = new ArrayList<>(CLUBS.values());
            Collections.sort(list, new Comparator<Club>() {
                @Override
                public int compare(Club a, Club b) {
                    return String.valueOf(a.shortName)
                            .compareToIgnoreCase(String.valueOf(b.shortName));
                }
            });
            return list;
        }
    }
}
