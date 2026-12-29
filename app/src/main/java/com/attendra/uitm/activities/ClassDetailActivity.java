package com.attendra.uitm.activities;

import com.attendra.uitm.helpers.ScreenHelper;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.ClassHelper;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.helpers.TestAccountsHelper;
import com.attendra.uitm.databinding.ClassDetailPageBinding;
import com.attendra.uitm.databinding.ItemPersonRowBinding;
import com.attendra.uitm.databinding.ItemSessionRowBinding;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.helpers.DateHelper;
import com.attendra.uitm.helpers.ScreenHelper;
import com.attendra.uitm.helpers.TextHelper;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Class Detail Page: one assigned class (course + group). */
public class ClassDetailActivity extends BaseActivity {

    private static final String EXTRA_COURSE = "courseId";
    private static final String EXTRA_GROUP = "groupId";

    /** Name and ID of one student in the roster. */
    private static final class Student {
        String name;
        String studentId;
    }

    /** Opens the page of one class. */
    public static void open(Context from, String courseId, String groupId) {
        Intent intent = new Intent(from, ClassDetailActivity.class);
        intent.putExtra(EXTRA_COURSE, courseId);
        intent.putExtra(EXTRA_GROUP, groupId);
        from.startActivity(intent);
    }

    private ClassDetailPageBinding binding;
    private String courseId;
    private String groupId;
    private final SessionHelper.Subscriptions subs = new SessionHelper.Subscriptions();
    private final Map<String, SessionHelper.Subscriptions.Handle> studentHandles = new HashMap<>();
    private SessionHelper.SessionWatcher watcher;

    private Map<String, Session> sessions = new HashMap<>();
    private boolean sessionsReady;
    /** Uid → student; a null value means that student's profile is still loading. */
    private final Map<String, Student> roster = new LinkedHashMap<>();
    private boolean rosterLoaded;
    private boolean seedReady;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ClassDetailPageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        // Swipe down to load the latest data again
        ScreenHelper.Refresh.setUp(binding.swipeRefresh, new Runnable() {
            @Override
            public void run() {
                reload();
            }
        });
        padForSystemBars(binding.detailRoot);

        courseId = getIntent().getStringExtra(EXTRA_COURSE);
        groupId = getIntent().getStringExtra(EXTRA_GROUP);
        binding.appbar.btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        binding.txtGroup.setText(groupId);
        ScreenHelper.Ui.setEmpty(binding.emptySessions, R.drawable.ic_clock,
                R.string.empty_class_sessions_title, R.string.empty_class_sessions_body);
        ScreenHelper.Ui.setEmpty(binding.emptyStudents, R.drawable.ic_book,
                R.string.empty_students_title, R.string.empty_students_body);
    }

    @Override
    protected void onStart() {
        super.onStart();
        startLoading();
    }

    /** Starts the listeners that load this page's data. Also used by swipe down to refresh. */
    private void startLoading() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            ScreenHelper.HomeRouter.openSplash(this);
            return;
        }

        loadSeed();

        watchSessions(user);

        watchStudents();
    }

    /** Loads course and group names. */
    private void loadSeed() {
        ClassHelper.SeedCache.load(new Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                seedReady = true;
                render();
            }

            @Override
            public void onError(String message) {
                showError(message);
            }
        });
    }

    /** Follows the lecturer's sessions. */
    private void watchSessions(FirebaseUser user) {
        watcher = new SessionHelper.SessionWatcher(new SessionHelper.SessionWatcher.Listener() {
            @Override
            public void onSessions(Map<String, Session> all, boolean ready) {
                sessions = all;
                sessionsReady = ready;
                render();
                if (ready) {
                    ScreenHelper.Refresh.done(binding.swipeRefresh);
                }
            }

            @Override
            public void onError(String message) {
                showError(message);
            }
        });
        watcher.watchIndex("lecturer",
                FirebaseHelper.Db.root().child("sessionsByLecturer").child(user.getUid()));
    }

    /** Follows the students of this group. */
    private void watchStudents() {
        subs.listen(FirebaseHelper.Db.root().child("studentsByGroup").child(groupId), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                // Only students in the lecturer's world (the Test Student is hidden).
                TestAccountsHelper.TestWorld.forLecturer(TestAccountsHelper.TestWorld.keys(snapshot), new Callback<Set<String>>() {
                    @Override
                    public void onSuccess(Set<String> uids) {
                        syncRoster(new ArrayList<>(uids));
                        rosterLoaded = true;
                        render();
                    }

                    @Override
                    public void onError(String message) {
                        rosterLoaded = true;
                        showError(message);
                        render();
                    }
                });
            }

            @Override
            public void onError(String message) {
                rosterLoaded = true;
                showError(message);
                render();
            }
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopLoading();
    }

    /** Stops the listeners started by startLoading(). */
    private void stopLoading() {
        subs.clear();
        studentHandles.clear();
        roster.clear();
        rosterLoaded = false;
        if (watcher != null) {
            watcher.stop();
        }
    }

    /** Loads the page again: stops the listeners and starts them again (no second listener). */
    private void reload() {
        stopLoading();
        startLoading();
    }

    /** Listens to students/{uid} for each student in the group. */
    private void syncRoster(List<String> uids) {
        for (String uid : new ArrayList<>(studentHandles.keySet())) {
            if (!uids.contains(uid)) {
                studentHandles.remove(uid).remove();
                roster.remove(uid);
            }
        }
        for (String uid : uids) {
            if (studentHandles.containsKey(uid)) continue;
            roster.put(uid, null);
            studentHandles.put(uid, subs.listen(FirebaseHelper.Db.root().child("students").child(uid),
                    new Callback<DataSnapshot>() {
                        @Override
                        public void onSuccess(DataSnapshot profile) {
                            Student s = new Student();
                            s.name = profile.child("name").getValue(String.class);
                            s.studentId = FirebaseHelper.Db.text(profile.child("studentId"));
                            roster.put(uid, s);
                            render();
                        }

                        @Override
                        public void onError(String message) {
                            showError(message);
                        }
                    }));
        }
    }

    /** Draws the whole page again. */
    private void render() {
        if (binding == null || !seedReady) return;

        Course course = ClassHelper.SeedCache.course(courseId);
        if (course != null && course.hasRealCode()) {
            binding.appbar.txtAppbarTitle.setText(course.code);
        } else {
            binding.appbar.txtAppbarTitle.setText(getString(R.string.class_title_fallback));
        }
        if (course != null) {
            binding.txtCourseName.setText(course.name);
        } else {
            binding.txtCourseName.setText(courseId);
        }

        renderSessions();
        renderStudents();
    }

    /** The sessions of this class, newest first. */
    private void renderSessions() {
        List<Session> mine = new ArrayList<>();
        int held = 0;
        for (Session s : sessions.values()) {
            if (courseId.equals(s.courseId) && s.groupIds().contains(groupId)) {
                mine.add(s);
                if (!s.isOpen()) {
                    held++;
                }
            }
        }
        if (sessionsReady) {
            binding.txtSessionsHeld.setText(getResources().getQuantityString(R.plurals.sessions_held,
                    held, held));
        } else {
            binding.txtSessionsHeld.setText("");
        }

        binding.listSessions.removeAllViews();
        if (mine.isEmpty()) {
            if (sessionsReady) {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.EMPTY, binding.txtSessionsLoading,
                        binding.emptySessions, binding.listSessions);
            } else {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.LOADING, binding.txtSessionsLoading,
                        binding.emptySessions, binding.listSessions);
            }
            return;
        }
        ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.CONTENT, binding.txtSessionsLoading, binding.emptySessions,
                binding.listSessions);
        // Weekly sessions more than 7 days ahead are listed in History > Upcoming only.
        long nextWeek = System.currentTimeMillis() + SessionHelper.Sessions.ONE_WEEK_MS;
        for (int i = mine.size() - 1; i >= 0; i--) {
            Session s = mine.get(i);
            if (s.seriesId != null && s.start > nextWeek) {
                mine.remove(i);
            }
        }
        Collections.sort(mine, new Comparator<Session>() {
            @Override
            public int compare(Session a, Session b) {
                return Long.compare(b.start, a.start);
            }
        }); // Newest first
        long now = System.currentTimeMillis();
        for (Session s : mine) {
            ItemSessionRowBinding row = ItemSessionRowBinding.inflate(getLayoutInflater(),
                    binding.listSessions, false);
            row.rowIcon.setImageResource(ScreenHelper.SessionText.icon(s));
            row.rowTitle.setText(s.title);
            row.rowMeta.setText(ScreenHelper.SessionText.join(DateHelper.Formats.shortDate(s.start),
                    DateHelper.Formats.timeRange(s.start, s.end), ScreenHelper.SessionText.room(this, s)));
            ScreenHelper.SessionText.statusChip(row.rowChip, s, now);
            row.getRoot().setClickable(false);
            row.getRoot().setBackground(null);
            ScreenHelper.Ui.addRow(binding.listSessions, row.getRoot());
        }
    }

    /** The students of this class, sorted by name. */
    private void renderStudents() {
        int count = roster.size();
        if (rosterLoaded) {
            binding.txtStudentCount.setText(getResources().getQuantityString(
                    R.plurals.students_count, count, count));
        } else {
            binding.txtStudentCount.setText("");
        }

        binding.listStudents.removeAllViews();
        if (!rosterLoaded || count == 0) {
            if (rosterLoaded) {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.EMPTY, binding.txtStudentsLoading,
                        binding.emptyStudents, binding.listStudents);
            } else {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.LOADING, binding.txtStudentsLoading,
                        binding.emptyStudents, binding.listStudents);
            }
            return;
        }
        ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.CONTENT, binding.txtStudentsLoading, binding.emptyStudents,
                binding.listStudents);

        List<Student> list = new ArrayList<>();
        for (Student s : roster.values()) {
            if (s != null) {
                list.add(s);
            }
        }
        Collections.sort(list, new Comparator<Student>() {
            @Override
            public int compare(Student a, Student b) {
                return String.valueOf(a.name)
                        .compareToIgnoreCase(String.valueOf(b.name));
            }
        });
        for (Student s : list) {
            ItemPersonRowBinding row = ItemPersonRowBinding.inflate(getLayoutInflater(),
                    binding.listStudents, false);
            String name;
            if (s.name == null) {
                name = "";
            } else {
                name = s.name;
            }
            row.personAvatar.setText(TextHelper.Names.initials(name));
            row.personName.setText(name);
            row.personMeta.setText(ScreenHelper.SessionText.join(s.studentId, groupId));
            ScreenHelper.Ui.addRow(binding.listStudents, row.getRoot());
        }
    }

    /** Shows an error message. */
    private void showError(String message) {
        if (binding != null) {
            ScreenHelper.Refresh.done(binding.swipeRefresh);
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }
}
