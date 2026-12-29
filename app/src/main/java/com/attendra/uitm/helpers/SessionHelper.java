package com.attendra.uitm.helpers;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.attendra.uitm.R;
import com.attendra.uitm.model.Attempt;
import com.attendra.uitm.model.Attendance;
import com.attendra.uitm.model.AttendanceRecord;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.model.Session;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.attendra.uitm.AttendraApp.str;

/**
 * Attendance sessions: creating them (Sessions), live lists for the dashboards (SessionWatcher), live data for one session (SessionAttendanceWatcher), sessions a student hid (HiddenSessions) and the listener list each screen cleans up (Subscriptions).
 */
public final class SessionHelper {

    private SessionHelper() {
    }

    // ============================================================
    // SECTION: Sessions (was data/SessionJava.java)
    // ============================================================

    /** Creates attendance sessions. */
    public static class Sessions {
    
        /** 7 days. Weekly sessions are this far apart. */
        public static final long ONE_WEEK_MS = 7L * 24 * 60 * 60 * 1000;
    
        // ============================================================
        // [CREATE] Create a new attendance session
        // ============================================================
        /**
         * Starts a session with ONE multi-path updateChildren, so the session, its indexes and the
         * notifications are all written or none are.
         */
        public void create(Session s, String title, String body, Callback<String> callback) {
            // A session by the Test Lecturer is marked isTest, so it stays in the test world.
            TestAccountsHelper.TestWorld.mine(Registration.ROLE_LECTURER, new Callback<Boolean>() {
                @Override
                public void onSuccess(Boolean test) {
                    s.isTest = test;
                    eligibleStudents(s, new Callback<Set<String>>() {
                        @Override
                        public void onSuccess(Set<String> students) {
                            write(s, students, title, body, callback);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [CREATE] Create one session for every chosen week
        // ============================================================
        /**
         * weeks = every row of the week list (ticked or not), each with its own date and time.
         * bodyStart = "ICT602 - BK-01"; each week adds its own "Check in 10:00 AM - 12:00 PM".
         */
        // Idea: Moodle Attendance "Repeat the session above as follows" (idea only, no code copied) - https://github.com/danmarsden/moodle-mod_attendance
        public void createSeries(Session s, List<DateHelper.RecurringWeeks.Week> weeks, String title,
                                 String bodyStart, Callback<String> callback) {
            TestAccountsHelper.TestWorld.mine(Registration.ROLE_LECTURER, new Callback<Boolean>() {
                @Override
                public void onSuccess(Boolean test) {
                    s.isTest = test;
                    eligibleStudents(s, new Callback<Set<String>>() {
                        @Override
                        public void onSuccess(Set<String> students) {
                            writeSeries(s, weeks, students, title, bodyStart, callback);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Saves the series and all its sessions with one write. Answers the first session's ID. */
        // Based on: Firebase docs "Read and Write Data on Android" (updateChildren) - https://firebase.google.com/docs/database/android/read-and-write
        private void writeSeries(Session s, List<DateHelper.RecurringWeeks.Week> weeks, Set<String> students,
                                 String title, String bodyStart, Callback<String> callback) {
            // SECTION 1: build the series
            Map<String, Object> updates = new HashMap<>();
            s.seriesId = FirebaseHelper.Db.root().child("sessionSeries").push().getKey();
            if (s.weekTotal <= 0) {
                // No semester dates: "Week 9 of 14" counts the rows (unticked weeks keep their number).
                // With semester dates the caller already set it (the semester's lecture weeks).
                s.weekTotal = weeks.size();
            }
            updates.put("sessionSeries/" + s.seriesId, seriesValues(s, weeks));
    
            // SECTION 2: one normal session per ticked week, with that week's own date and time.
            // Same groups, venue and radius for all. Late = the same minutes after each start.
            long lateMinutes = s.lateAfter - s.start;
            String firstId = null;
            for (DateHelper.RecurringWeeks.Week w : DateHelper.RecurringWeeks.ticked(weeks)) {
                s.start = w.start;
                s.end = w.end;
                s.lateAfter = w.start + lateMinutes;
                s.weekNo = w.weekNo;
                String id = FirebaseHelper.Db.root().child("sessions").push().getKey();
                if (firstId == null) {
                    firstId = id;
                }
                String body = ScreenHelper.SessionText.join(bodyStart,
                        str(R.string.notify_body_time, DateHelper.Formats.timeRange(w.start, w.end)));
                addSession(updates, id, s, students, title, body);
            }
    
            // SECTION 3: save everything with one write (all or nothing)
            final String answer = firstId;
            FirebaseHelper.Db.write(updates, new Callback<Void>() {
                @Override
                public void onSuccess(Void unused) {
                    callback.onSuccess(answer);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** The fields saved in sessionSeries/{seriesId}. */
        private static Map<String, Object> seriesValues(Session s, List<DateHelper.RecurringWeeks.Week> weeks) {
            Map<String, Object> skipped = new HashMap<>();
            for (int week : DateHelper.RecurringWeeks.skipped(weeks)) {
                skipped.put("w" + week, true);
            }
            Map<String, Object> series = new HashMap<>();
            series.put("lecturerUid", s.lecturerUid);
            series.put("title", s.title);
            if (s.isClub()) {
                series.put("clubId", s.clubId);
            } else {
                series.put("courseId", s.courseId);
                series.put("groups", s.groups);
            }
            series.put("where", s.where);
            series.put("startTime", s.start);
            series.put("endTime", s.end);
            series.put("lateAfter", s.lateAfter);
            series.put("weeks", s.weekTotal);
            if (s.semesterId != null) {
                series.put("semesterId", s.semesterId);
            }
            series.put("skippedWeeks", skipped);
            series.put("createdAt", ServerValue.TIMESTAMP);
            return series;
        }
    
        // ============================================================
        // [DELETE] Cancel weeks that have not started
        // ============================================================
        /**
         * Removes future weeks of ONE series, with their waiting notifications, and tells each student
         * once that the week(s) are cancelled. Weeks that are open or closed are never touched.
         */
        public void cancelWeeks(List<Session> weeks, Callback<Void> callback) {
            // STEP 1: only weeks that have not started can be cancelled
            long now = System.currentTimeMillis();
            for (Session s : weeks) {
                if (!s.isFutureWeek(now)) {
                    callback.onError(str(R.string.week_not_future));
                    return;
                }
            }
            eligibleStudents(weeks.get(0), new Callback<Set<String>>() {
                @Override
                public void onSuccess(Set<String> students) {
                    Map<String, Object> updates = new HashMap<>();
                    // STEP 2: "Cancelled: ICT602 lecture" for each student, shown now
                    for (String uid : students) {
                        String key = FirebaseHelper.Db.root().child("notifications").child(uid).push().getKey();
                        updates.put("notifications/" + uid + "/" + key, cancelNotice(weeks));
                    }
                    // STEP 3: remove each week, its indexes and its waiting notification
                    for (Session s : weeks) {
                        updates.put("sessions/" + s.id, null); // Null deletes the node
                        updates.put("sessionsByLecturer/" + s.lecturerUid + "/" + s.id, null);
                        if (s.isClub()) {
                            updates.put("sessionsByClub/" + s.clubId + "/" + s.id, null);
                        } else {
                            for (String g : s.groupIds()) {
                                updates.put("sessionsByGroup/" + g + "/" + s.id, null);
                            }
                        }
                        for (String uid : students) {
                            updates.put("notifications/" + uid + "/" + s.id, null);
                        }
                    }
                    // STEP 4: one write, all or nothing
                    FirebaseHelper.Db.write(updates, callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** "Cancelled: ICT602 lecture" + "Week 5 on Mon 9 Nov is cancelled" (or several weeks). */
        private static Map<String, Object> cancelNotice(List<Session> weeks) {
            Session first = weeks.get(0);
            String body;
            if (weeks.size() == 1) {
                body = str(R.string.notify_cancelled_body,
                        str(R.string.repeat_week, (int) first.weekNo), DateHelper.Formats.shortDate(first.start));
            } else {
                List<Integer> numbers = new ArrayList<>();
                for (Session s : weeks) {
                    numbers.add((int) s.weekNo);
                }
                Collections.sort(numbers);
                body = str(R.string.notify_cancelled_many, DateHelper.RecurringWeeks.join(numbers));
            }
            Map<String, Object> n = new HashMap<>();
            n.put("title", str(R.string.notify_cancelled_title, first.title));
            n.put("body", body);
            n.put("sessionId", first.id); // The rules check the lecturer owns this session
            n.put("type", "cancelled");
            n.put("time", ServerValue.TIMESTAMP);
            n.put("read", false);
            return n;
        }
    
        // ============================================================
        // [UPDATE] Move ONE future week to a new date and time
        // ============================================================
        /**
         * Changes the date/time of one week that has not started (e.g. a replacement class), and moves
         * its waiting notification so students still get it when the week opens.
         * body = the new notification text ("ICT602 - BK-01 - Check in 2:00 PM - 4:00 PM").
         */
        public void moveWeek(Session s, long start, long end, String body, Callback<Void> callback) {
            // STEP 1: open or closed weeks can't be moved, and the new time must be in the future
            long now = System.currentTimeMillis();
            if (!s.isFutureWeek(now) || start <= now) {
                callback.onError(str(R.string.week_not_future));
                return;
            }
            if (end <= start) {
                callback.onError(str(R.string.week_edit_order));
                return;
            }
    
            // STEP 2: the new times. Late = the same minutes after the start as before.
            Map<String, Object> updates = new HashMap<>();
            updates.put("sessions/" + s.id + "/start", start);
            updates.put("sessions/" + s.id + "/end", end);
            updates.put("sessions/" + s.id + "/lateAfter", start + (s.lateAfter - s.start));
    
            // STEP 3: move each student's waiting notification, then save with one write
            eligibleStudents(s, new Callback<Set<String>>() {
                @Override
                public void onSuccess(Set<String> students) {
                    moveNotifications(s.id, new ArrayList<>(students), 0, start, body, updates,
                            callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Finds each student's notification for the week (one at a time), then writes everything. */
        private static void moveNotifications(String sid, List<String> students, int i, long start,
                                              String body, Map<String, Object> updates,
                                              Callback<Void> callback) {
            if (i == students.size()) {
                FirebaseHelper.Db.write(updates, callback);
                return;
            }
            String uid = students.get(i);
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("notifications").child(uid)
                    .orderByChild("sessionId").equalTo(sid), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot found) {
                    for (DataSnapshot n : found.getChildren()) {
                        if (n.hasChild("showAt")) { // Only the waiting "New session" notification
                            updates.put("notifications/" + uid + "/" + n.getKey() + "/showAt", start);
                            updates.put("notifications/" + uid + "/" + n.getKey() + "/body", body);
                        }
                    }
                    moveNotifications(sid, students, i + 1, start, body, updates, callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Paths that list who may attend: studentsByGroup/{g} for each group, or clubMembers/{club}. */
        public static List<String> eligibleIndexPaths(Session s) {
            List<String> paths = new ArrayList<>();
            if (s.isClub()) {
                paths.add("clubMembers/" + s.clubId);
            } else {
                for (String g : s.groupIds()) {
                    paths.add("studentsByGroup/" + g);
                }
            }
            return paths;
        }
    
        // ============================================================
        // [READ] Get the students who can join a session
        // ============================================================
        /**
         * Reads, once and fresh, the uids of every student who may attend the session: the group/club
         * members in the same world as the session (real or test).
         */
        public static void eligibleStudents(Session s, Callback<Set<String>> callback) {
            readEligible(eligibleIndexPaths(s), 0, new LinkedHashSet<>(), new Callback<Set<String>>() {
                @Override
                public void onSuccess(Set<String> uids) {
                    TestAccountsHelper.TestWorld.filter(uids, TestAccountsHelper.TestWorld.of(s), callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Reads the index nodes one after another and collects the student uids. */
        private static void readEligible(List<String> paths, int i, Set<String> into,
                                  Callback<Set<String>> callback) {
            if (i == paths.size()) {
                callback.onSuccess(into);
                return;
            }
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child(paths.get(i)), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        into.add(child.getKey());
                    }
                    readEligible(paths, i + 1, into, callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ------------------------------------------------------------ delete
    
        // ============================================================
        // [DELETE] Delete a session and its records
        // ============================================================
        /** Deletes a CLOSED session for good (the lecturer owns it). */
        public void delete(Session s, Callback<Void> callback) {
            if (!Session.STATUS_CLOSED.equals(s.status)) {
                callback.onError(str(R.string.delete_open_refused));
                return;
            }
            eligibleStudents(s, new Callback<Set<String>>() {
                @Override
                public void onSuccess(Set<String> eligible) {
                    FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("attendance").child(s.id), new Callback<DataSnapshot>() {
                        @Override
                        public void onSuccess(DataSnapshot records) {
                            Set<String> withRecord = new LinkedHashSet<>();
                            for (DataSnapshot r : records.getChildren()) {
                                withRecord.add(r.getKey());
                            }
                            Set<String> students = new LinkedHashSet<>(eligible);
                            students.addAll(withRecord);
    
                            Map<String, Object> updates = new HashMap<>();
                            updates.put("sessions/" + s.id, null);
                            updates.put("sessionsByLecturer/" + s.lecturerUid + "/" + s.id, null);
                            if (s.isClub()) {
                                updates.put("sessionsByClub/" + s.clubId + "/" + s.id, null);
                            } else {
                                for (String g : s.groupIds()) {
                                    updates.put("sessionsByGroup/" + g + "/" + s.id, null);
                                }
                            }
                            updates.put("attendance/" + s.id, null);
                            updates.put("attempts/" + s.id, null);
                            for (String uid : withRecord) {
                                updates.put("studentAttendance/" + uid + "/" + s.id, null);
                            }
                            addNotificationPaths(s.id, new ArrayList<>(students), 0, updates, callback);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Finds each student's notifications about the session, one student at a time, then writes. */
        private static void addNotificationPaths(String sid, List<String> students, int i,
                                                 Map<String, Object> updates, Callback<Void> callback) {
            if (i == students.size()) {
                FirebaseHelper.Db.write(updates, callback);
                return;
            }
            String uid = students.get(i);
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("notifications").child(uid)
                    .orderByChild("sessionId").equalTo(sid), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot found) {
                    for (DataSnapshot n : found.getChildren()) {
                        updates.put("notifications/" + uid + "/" + n.getKey(), null);
                    }
                    addNotificationPaths(sid, students, i + 1, updates, callback);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Puts the session, its indexes and the notifications in one map and saves the map. */
        // Based on: firebase/quickstart-android NewPostFragment.writeNewPost (push().getKey() + updateChildren) - https://github.com/firebase/quickstart-android/blob/master/database/app/src/main/java/com/google/firebase/quickstart/database/java/NewPostFragment.java
        private void write(Session s, Set<String> students, String title, String body,
                           Callback<String> callback) {
            // SECTION 1: make the session ID
            // push() makes a unique, time-ordered key on the phone; nothing is sent yet.
            String id = FirebaseHelper.Db.root().child("sessions").push().getKey();
            if (id == null) {
                callback.onError(str(R.string.error_generic));
                return;
            }
    
            // SECTION 2: the session, its index nodes and its notifications
            Map<String, Object> updates = new HashMap<>();
            addSession(updates, id, s, students, title, body);
    
            // SECTION 3: save everything with one write
            FirebaseHelper.Db.write(updates, new Callback<Void>() {
                @Override
                public void onSuccess(Void unused) {
                    callback.onSuccess(id);
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Adds one session, its index nodes and one notification per student to the map. */
        private static void addSession(Map<String, Object> updates, String id, Session s,
                                       Set<String> students, String title, String body) {
            updates.put("sessions/" + id, sessionValues(s));
            updates.put("sessionsByLecturer/" + s.lecturerUid + "/" + id, true);
            if (s.isClub()) {
                updates.put("sessionsByClub/" + s.clubId + "/" + id, true);
            } else {
                for (String g : s.groupIds()) {
                    updates.put("sessionsByGroup/" + g + "/" + id, true);
                }
            }
    
            for (String studentUid : students) {
                Map<String, Object> n = new HashMap<>();
                n.put("title", title);
                n.put("body", body);
                n.put("sessionId", id);
                n.put("time", ServerValue.TIMESTAMP);
                n.put("read", false);
                String key = FirebaseHelper.Db.root().child("notifications").child(studentUid).push().getKey();
                if (s.seriesId != null) {
                    // Shown when the week starts. The session ID is the key, so cancelling the week
                    // can delete it without searching.
                    n.put("showAt", s.start);
                    key = id;
                } else if (ClassHelper.SeedCache.codeForSession(s.start).compareTo(
                        ClassHelper.SeedCache.codeForSession(System.currentTimeMillis())) > 0) {
                    // A single session prepared for next semester: shown when it starts, not now
                    n.put("showAt", s.start);
                }
                updates.put("notifications/" + studentUid + "/" + key, n);
            }
        }
    
        /** The fields saved in sessions/{id}. */
        private static Map<String, Object> sessionValues(Session s) {
            Map<String, Object> session = new HashMap<>();
            session.put("lecturerUid", s.lecturerUid);
            session.put("type", s.type);
            session.put("title", s.title);
            if (s.isClub()) {
                session.put("clubId", s.clubId);
            } else {
                session.put("courseId", s.courseId);
                session.put("groups", s.groups);
            }
            session.put("where", s.where);
            if ("building".equals(s.where)) {
                session.put("building", s.building);
                session.put("venueId", s.venueId);
            } else if (s.placeName != null && !s.placeName.isEmpty()) {
                // Pin session: the place the lecturer picked in search (optional).
                session.put("placeName", s.placeName);
            }
            session.put("lat", s.lat);
            session.put("lng", s.lng);
            session.put("radius", s.radius);
            session.put("start", s.start);
            session.put("end", s.end);
            session.put("lateAfter", s.lateAfter);
            session.put("status", Session.STATUS_OPEN);
            session.put("createdAt", ServerValue.TIMESTAMP);
            if (s.isTest) {
                session.put("isTest", true);
            }
            if (s.seriesId != null) {
                session.put("seriesId", s.seriesId);
                session.put("weekNo", s.weekNo);
                session.put("weekTotal", s.weekTotal);
                if (s.semesterId != null) {
                    session.put("semesterId", s.semesterId);
                }
            }
            return session;
        }
    }

    // ============================================================
    // SECTION: SessionWatcher (was data/SessionWatcher.java)
    // ============================================================

    /**
     * Keeps a live list of sessions found through one or more index nodes, e.g.
     * sessionsByLecturer/{uid} (lecturer dashboard) sessionsByGroup/{groupId} (student dashboard)
     * sessionsByClub/{clubId} (student dashboard, one per club)
     */
    public static class SessionWatcher {
    
        public interface Listener {
            void onSessions(Map<String, Session> sessions, boolean ready);
    
            void onError(String message);
        }
    
        private final Subscriptions subs = new Subscriptions();
        private final Listener listener;
    
        /** Index name → listener on that index. */
        private final Map<String, Subscriptions.Handle> indexHandles = new HashMap<>();
        /** Index name → session IDs it lists. */
        private final Map<String, Set<String>> idsByIndex = new HashMap<>();
        /** Session ID → listener on sessions/{id}. */
        private final Map<String, Subscriptions.Handle> sessionHandles = new HashMap<>();
        private final Map<String, Session> sessions = new LinkedHashMap<>();
        /** Session IDs whose node has arrived at least once. */
        private final Set<String> loaded = new HashSet<>();
    
        public SessionWatcher(Listener listener) {
            this.listener = listener;
        }
    
        /** Starts following an index node. */
        public void watchIndex(String name, Query index) {
            if (indexHandles.containsKey(name)) return;
            idsByIndex.put(name, null);
            indexHandles.put(name, subs.listen(index, new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    Set<String> ids = new HashSet<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        ids.add(child.getKey());
                    }
                    idsByIndex.put(name, ids);
                    sync();
                }
    
                @Override
                public void onError(String message) {
                    idsByIndex.put(name, new HashSet<>());
                    listener.onError(message);
                    sync();
                }
            }));
            sync();
        }
    
        /** Stops following an index node (e.g. the student left a club). */
        public void unwatchIndex(String name) {
            Subscriptions.Handle h = indexHandles.remove(name);
            if (h != null) {
                h.remove();
            }
            idsByIndex.remove(name);
            sync();
        }
    
        /** Names of the indexes being followed. */
        public Set<String> indexNames() {
            return new HashSet<>(indexHandles.keySet());
        }
    
        /** Removes every listener. */
        public void stop() {
            subs.clear();
            indexHandles.clear();
            idsByIndex.clear();
            sessionHandles.clear();
            sessions.clear();
            loaded.clear();
        }
    
        /** Adds listeners for new IDs, removes them for IDs no index lists any more. */
        private void sync() {
            Set<String> wanted = new HashSet<>();
            for (Set<String> ids : idsByIndex.values()) {
                if (ids != null) {
                    wanted.addAll(ids);
                }
            }
            for (String id : new HashSet<>(sessionHandles.keySet())) {
                if (!wanted.contains(id)) {
                    sessionHandles.remove(id).remove();
                    sessions.remove(id);
                    loaded.remove(id);
                }
            }
            for (String id : wanted) {
                if (!sessionHandles.containsKey(id)) {
                    listenToSession(id);
                }
            }
            publish();
        }
    
        /** Follows one session. */
        private void listenToSession(String id) {
            sessionHandles.put(id, subs.listen(FirebaseHelper.Db.root().child("sessions").child(id),
                    new Callback<DataSnapshot>() {
                        @Override
                        public void onSuccess(DataSnapshot snapshot) {
                            Session s = snapshot.getValue(Session.class);
                            if (s != null) {
                                s.id = id;
                                sessions.put(id, s);
                            } else {
                                sessions.remove(id); // Index points at a deleted session
                            }
                            loaded.add(id);
                            publish();
                        }
    
                        @Override
                        public void onError(String message) {
                            loaded.add(id);
                            listener.onError(message);
                            publish();
                        }
                    }));
        }
    
        /** Tells the page about the newest list. */
        private void publish() {
            boolean ready = !idsByIndex.containsValue(null)
                    && loaded.containsAll(sessionHandles.keySet());
            listener.onSessions(new LinkedHashMap<>(sessions), ready);
        }
    }

    // ============================================================
    // SECTION: SessionAttendanceWatcher (was data/SessionAttendanceWatcher.java)
    // ============================================================

    /**
     * Everything the Live Monitor and the Session Report show about ONE session, kept up to date with
     * ValueEventListeners.
     */
    public static class SessionAttendanceWatcher {
    
        public interface Listener {
            /** Something changed; read the public fields and redraw. */
            void onChanged();
    
            void onError(String message);
        }
    
        /** Name and ID of one student. */
        public static final class Person {
            public final String name;
            public final String studentId;
            public final String groupId;
    
            Person(String name, String studentId, String groupId) {
                if (name == null) {
                    this.name = "";
                } else {
                    this.name = name;
                }
                if (studentId == null) {
                    this.studentId = "";
                } else {
                    this.studentId = studentId;
                }
                if (groupId == null) {
                    this.groupId = "";
                } else {
                    this.groupId = groupId;
                }
            }
        }
    
        private final String sessionId;
        private final Listener listener;
        private final Subscriptions subs = new Subscriptions();
        private boolean indexesAttached;
    
        @Nullable
        public Session session;
        /** Uid → record. */
        @Nullable
        public Map<String, AttendanceRecord> records;
        /** All attempts, oldest first. */
        @Nullable
        public List<Attempt> attempts;
        /**
         * The latest raw snapshots of attendance/{sid} and attempts/{sid}, for the live check-in map
         * (MapHelper.LiveCheckInMap.fromSnapshots).
         */
        @Nullable
        public DataSnapshot attendanceSnapshot;
        @Nullable
        public DataSnapshot attemptsSnapshot;
        /** Index path → its student uids; null value = that index is still loading. */
        private final Map<String, Set<String>> eligibleByIndex = new LinkedHashMap<>();
        public final Map<String, Person> people = new HashMap<>();
        private final Set<String> lookups = new HashSet<>();
    
        public SessionAttendanceWatcher(String sessionId, Listener listener) {
            this.sessionId = sessionId;
            this.listener = listener;
        }
    
        /** Starts following the session. */
        public void start() {
            listenToSession();
            listenToAttendance();
            listenToAttempts();
        }
    
        /** Follows the session itself (time, radius, status). */
        private void listenToSession() {
            subs.listen(FirebaseHelper.Db.root().child("sessions").child(sessionId), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    session = snapshot.getValue(Session.class);
                    if (session != null) {
                        session.id = sessionId;
                        attachIndexes(session);
                    }
                    listener.onChanged();
                }
    
                @Override
                public void onError(String message) {
                    listener.onError(message);
                }
            });
        }
    
        /** Follows the attendance records of the session. */
        private void listenToAttendance() {
            subs.listen(FirebaseHelper.Db.root().child("attendance").child(sessionId), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    Map<String, AttendanceRecord> map = new LinkedHashMap<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        AttendanceRecord r = child.getValue(AttendanceRecord.class);
                        if (r != null) {
                            map.put(child.getKey(), r);
                            lookUp(child.getKey());
                        }
                    }
                    records = map;
                    attendanceSnapshot = snapshot;
                    listener.onChanged();
                }
    
                @Override
                public void onError(String message) {
                    listener.onError(message);
                }
            });
        }
    
        /** Follows the check-in attempts of the session. */
        private void listenToAttempts() {
            subs.listen(FirebaseHelper.Db.root().child("attempts").child(sessionId), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    List<Attempt> list = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Attempt a = child.getValue(Attempt.class);
                        if (a != null) {
                            list.add(a);
                            lookUp(a.uid);
                        }
                    }
                    attempts = list;
                    attemptsSnapshot = snapshot;
                    listener.onChanged();
                }
    
                @Override
                public void onError(String message) {
                    listener.onError(message);
                }
            });
        }
    
        /** Stops every listener. */
        public void stop() {
            subs.clear();
            indexesAttached = false;
            eligibleByIndex.clear();
        }
    
        /** The groups (or club) never change, so their indexes are attached once. */
        private void attachIndexes(Session s) {
            if (indexesAttached) return;
            indexesAttached = true;
            for (String path : Sessions.eligibleIndexPaths(s)) {
                eligibleByIndex.put(path, null);
                subs.listen(FirebaseHelper.Db.root().child(path), new Callback<DataSnapshot>() {
                    @Override
                    public void onSuccess(DataSnapshot snapshot) {
                        // Only students in the session's world (real or test) are expected.
                        TestAccountsHelper.TestWorld.filter(TestAccountsHelper.TestWorld.keys(snapshot), TestAccountsHelper.TestWorld.of(s),
                                new Callback<Set<String>>() {
                                    @Override
                                    public void onSuccess(Set<String> uids) {
                                        if (!eligibleByIndex.containsKey(path)) return; // stopped
                                        for (String uid : uids) {
                                            lookUp(uid);
                                        }
                                        eligibleByIndex.put(path, uids);
                                        listener.onChanged();
                                    }
    
                                    @Override
                                    public void onError(String message) {
                                        listener.onError(message);
                                    }
                                });
                    }
    
                    @Override
                    public void onError(String message) {
                        listener.onError(message);
                    }
                });
            }
        }
    
        /** Reads students/{uid} once for a uid we have not seen yet. */
        private void lookUp(@Nullable String uid) {
            if (uid == null || !lookups.add(uid)) return;
            FirebaseHelper.Db.readOnce(FirebaseHelper.Db.root().child("students").child(uid), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot p) {
                    people.put(uid, new Person(p.child("name").getValue(String.class),
                            FirebaseHelper.Db.text(p.child("studentId")),
                            p.child("groupId").getValue(String.class)));
                    listener.onChanged();
                }
    
                @Override
                public void onError(String message) {
                    lookups.remove(uid); // Try again on the next update
                }
            });
        }
    
        // --------------------------------------------------------------- results
    
        /** True once the session, its records, attempts and eligible lists have all loaded. */
        public boolean ready() {
            return session != null && records != null && attempts != null && indexesAttached
                    && !eligibleByIndex.containsValue(null);
        }
    
        /** Everyone who may attend, plus anyone with a record (e.g. marked before leaving a group). */
        public Set<String> eligible() {
            Set<String> all = new LinkedHashSet<>();
            for (Set<String> uids : eligibleByIndex.values()) {
                if (uids != null) {
                    all.addAll(uids);
                }
            }
            if (records != null) {
                all.addAll(records.keySet());
            }
            return all;
        }
    
        /** The student's status (present, late, absent), or null if none yet. */
        @Nullable
        public String statusOf(String uid) {
            AttendanceRecord r;
            if (records == null) {
                r = null;
            } else {
                r = records.get(uid);
            }
            if (r == null) {
                return null;
            }
            return r.status;
        }
    
        /** How many records have this status. */
        public int count(String status) {
            int n = 0;
            if (records != null) {
                for (AttendanceRecord r : records.values()) {
                    if (status.equals(r.status)) {
                        n++;
                    }
                }
            }
            return n;
        }
    
        /** Eligible students with no record yet ("Not yet"). */
        public List<String> notYet() {
            List<String> list = new ArrayList<>();
            for (String uid : eligible()) {
                if (statusOf(uid) == null) {
                    list.add(uid);
                }
            }
            return list;
        }
    
        /** Rejected attempts, newest first. */
        public List<Attempt> rejectedAttempts() {
            List<Attempt> list = new ArrayList<>();
            if (attempts != null) {
                for (Attempt a : attempts) {
                    if (a.isRejected()) {
                        list.add(0, a);
                    }
                }
            }
            return list;
        }
    
        /**
         * The "Rejected" count: students whose attempts were rejected and who are still not checked in
         * (a later successful check-in no longer counts).
         */
        public int rejectedCount() {
            Set<String> uids = new HashSet<>();
            for (Attempt a : rejectedAttempts()) {
                if (a.uid != null && !Attendance.attended(statusOf(a.uid))) {
                    uids.add(a.uid);
                }
            }
            return uids.size();
        }
    
        /** The student's name and ID (empty while loading). */
        public Person person(String uid) {
            Person p = people.get(uid);
            if (p != null) {
                return p;
            }
            return new Person("", "", "");
        }
    }

    // ============================================================
    // SECTION: HiddenSessions (was data/HiddenSessions.java)
    // ============================================================

    /**
     * hiddenSessions/{uid}/{sid} = true: closed sessions a student has hidden from their own lists (My
     * Attendance history, Notifications).
     */
    public static final class HiddenSessions {
    
        private HiddenSessions() {
        }
    
        /** The student's hidden sessions: hiddenSessions/{uid}. */
        public static DatabaseReference ref(String uid) {
            return FirebaseHelper.Db.root().child("hiddenSessions").child(uid);
        }
    
        /** The hidden session IDs in a snapshot of hiddenSessions/{uid}. */
        public static Set<String> ids(DataSnapshot snapshot) {
            Set<String> ids = new HashSet<>();
            for (DataSnapshot child : snapshot.getChildren()) {
                if (Boolean.TRUE.equals(child.getValue(Boolean.class))) {
                    ids.add(child.getKey());
                }
            }
            return ids;
        }
    
        // ============================================================
        // [CREATE] Hide a session from the student's list
        // ============================================================
        /** Hides a closed session. */
        public static void hide(String uid, String sessionId, Callback<Void> callback) {
            set(uid, sessionId, true, callback);
        }
    
        // ============================================================
        // [DELETE] Show the hidden session again
        // ============================================================
        public static void unhide(String uid, String sessionId, Callback<Void> callback) {
            set(uid, sessionId, null, callback);
        }
    
        /** Saves true (hidden) or null (shown again). */
        private static void set(String uid, String sessionId, Object value, Callback<Void> callback) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("hiddenSessions/" + uid + "/" + sessionId, value);
            FirebaseHelper.Db.write(updates, callback);
        }
    }

    // ============================================================
    // SECTION: Subscriptions (was data/Subscriptions.java)
    // ============================================================

    /**
     * Keeps track of live database listeners (ValueEventListeners) so a screen can remove all of them
     * at once.
     */
    public static class Subscriptions {
    
        /** One attached listener. */
        public final class Handle {
            private final Query query;
            private final ValueEventListener listener;
    
            private Handle(Query query, ValueEventListener listener) {
                this.query = query;
                this.listener = listener;
            }
    
            /** Stops this listener. */
            public void remove() {
                query.removeEventListener(listener);
                handles.remove(this);
            }
        }
    
        private final List<Handle> handles = new ArrayList<>();
    
        /**
         * Calls onSuccess with the current value straight away, then again every time the data changes.
         */
        public Handle listen(Query query, Callback<DataSnapshot> callback) {
            ValueEventListener listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    callback.onSuccess(snapshot);
                }
    
                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    callback.onError(FirebaseHelper.AuthErrors.database(error));
                }
            };
            query.addValueEventListener(listener);
            Handle handle = new Handle(query, listener);
            handles.add(handle);
            return handle;
        }
    
        /** Removes every listener added through this object. */
        public void clear() {
            for (Handle h : new ArrayList<>(handles)) {
                h.remove();
            }
        }
    }
}
