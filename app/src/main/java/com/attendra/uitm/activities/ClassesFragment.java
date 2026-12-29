package com.attendra.uitm.activities;

import com.attendra.uitm.helpers.ScreenHelper;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.ClassHelper;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.helpers.TestAccountsHelper;
import com.attendra.uitm.databinding.ClassesPageBinding;
import com.attendra.uitm.databinding.ItemClassCardBinding;
import com.attendra.uitm.databinding.ItemClubRowBinding;
import com.attendra.uitm.model.Club;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.model.TeachingAssignment;
import com.attendra.uitm.helpers.DateHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lecturer Classes tab. */
public class ClassesFragment extends Fragment {

    private ClassesPageBinding binding;
    private final SessionHelper.Subscriptions subs = new SessionHelper.Subscriptions();

    private List<TeachingAssignment> assignments; // Null = not loaded yet
    private boolean showPrevious;
    private List<String> clubIds;         // Null = not loaded yet
    /** groupId or clubId → count. */
    private final Map<String, Integer> groupCounts = new HashMap<>();
    private final Map<String, Integer> clubCounts = new HashMap<>();
    private final Map<String, SessionHelper.Subscriptions.Handle> countHandles = new HashMap<>();
    private boolean seedReady;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = ClassesPageBinding.inflate(inflater, container, false);
        // Swipe down to load the latest data again
        ScreenHelper.Refresh.setUp(binding.swipeRefresh, new Runnable() {
            @Override
            public void run() {
                reload();
            }
        });
        ScreenHelper.Ui.setEmpty(binding.emptyClasses, R.drawable.ic_book,
                R.string.empty_classes_title, R.string.empty_classes_body);
        ScreenHelper.Ui.setEmpty(binding.emptyClubs, R.drawable.ic_star,
                R.string.empty_advised_title, R.string.empty_advised_body);
        binding.btnAddClass.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AddTeachingClassActivity.open(requireContext());
            }
        });
        binding.btnTogglePrevious.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPrevious = !showPrevious;
                render();
            }
        });
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        startLoading();
    }

    /** Starts the listeners that load this page's data. Also used by swipe down to refresh. */
    private void startLoading() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String uid = user.getUid();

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

        subs.listen(ClassHelper.Teaching.ref(uid), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                assignments = ClassHelper.Teaching.parse(snapshot);
                for (TeachingAssignment a : assignments) {
                    watchCount("studentsByGroup/", a.groupId, groupCounts);
                }
                render();
                if (binding != null) {
                    ScreenHelper.Refresh.done(binding.swipeRefresh);
                }
            }

            @Override
            public void onError(String message) {
                assignments = new ArrayList<>();
                showError(message);
                render();
            }
        });

        String role = Registration.ROLE_LECTURER;
        subs.listen(FirebaseHelper.User.clubsQuery(uid, role), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                clubIds = FirebaseHelper.User.clubIds(snapshot, uid, role);
                for (String id : clubIds) {
                    watchCount("clubMembers/", id, clubCounts);
                }
                render();
            }

            @Override
            public void onError(String message) {
                clubIds = new ArrayList<>();
                showError(message);
                render();
            }
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        stopLoading();
    }

    /** Stops the listeners started by startLoading(). */
    private void stopLoading() {
        subs.clear();
        countHandles.clear();
        groupCounts.clear();
        clubCounts.clear();
        assignments = null;
        clubIds = null;
    }

    /** Loads the page again: stops the listeners and starts them again (no second listener). */
    private void reload() {
        stopLoading();
        startLoading();
    }

    /** Live count of the children of {prefix}{id}, e.g. studentsByGroup/CDCS2405A. */
    private void watchCount(String prefix, String id, Map<String, Integer> into) {
        String path = prefix + id;
        if (countHandles.containsKey(path)) return;
        countHandles.put(path, subs.listen(FirebaseHelper.Db.root().child(path), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                // Count only students in the lecturer's world (the Test Student is hidden).
                TestAccountsHelper.TestWorld.forLecturer(TestAccountsHelper.TestWorld.keys(snapshot), new Callback<Set<String>>() {
                    @Override
                    public void onSuccess(Set<String> uids) {
                        if (!countHandles.containsKey(path)) return; // stopped
                        into.put(id, uids.size());
                        render();
                    }

                    @Override
                    public void onError(String message) {
                        showError(message);
                    }
                });
            }

            @Override
            public void onError(String message) {
                showError(message);
            }
        }));
    }

    /** Draws the whole page again. */
    private void render() {
        if (binding == null || !seedReady) return;
        renderSemester();
        renderClasses();
        renderClubs();
    }

    /** "Semester: September 2026 – February 2027", from the semesters node and today's date. */
    private void renderSemester() {
        String months = DateHelper.SemesterUtil.monthsOf(
                ClassHelper.SeedCache.runningSemester(System.currentTimeMillis()));
        if (months == null) {
            binding.bannerSemester.setVisibility(View.GONE); // No semester dates to show
            return;
        }
        binding.txtSemester.setText(getString(R.string.teach_semester_line, months));
        binding.bannerSemester.setVisibility(View.VISIBLE);
    }

    /** One card per teaching class. */
    private void renderClasses() {
        binding.listClasses.removeAllViews();
        binding.listPrevious.removeAllViews();
        binding.listNext.removeAllViews();
        // Main list: this semester. Next semester's classes have their own heading below it.
        String current = ClassHelper.SeedCache.currentCode();
        List<TeachingAssignment> active = new ArrayList<>();
        List<TeachingAssignment> next = new ArrayList<>();
        List<TeachingAssignment> previous = new ArrayList<>();
        if (assignments != null) {
            for (TeachingAssignment a : assignments) {
                int compared = ClassHelper.SeedCache.codeOf(a.semester).compareTo(current);
                if (compared < 0) {
                    previous.add(a);
                } else if (compared > 0) {
                    next.add(a);
                } else {
                    active.add(a);
                }
            }
        }
        if (previous.isEmpty()) {
            binding.btnTogglePrevious.setVisibility(View.GONE);
        } else {
            binding.btnTogglePrevious.setVisibility(View.VISIBLE);
        }
        if (showPrevious) {
            binding.btnTogglePrevious.setText(R.string.teach_hide_previous);
        } else {
            binding.btnTogglePrevious.setText(R.string.teach_show_previous);
        }
        if (showPrevious && !previous.isEmpty()) {
            binding.listPrevious.setVisibility(View.VISIBLE);
        } else {
            binding.listPrevious.setVisibility(View.GONE);
        }
        for (TeachingAssignment a : previous) {
            addClassCard(binding.listPrevious, a, false);
        }
        if (next.isEmpty()) {
            binding.txtNextSemester.setVisibility(View.GONE);
        } else {
            binding.txtNextSemester.setVisibility(View.VISIBLE);
            binding.txtNextSemester.setText(getString(R.string.teach_semester_line,
                    ClassHelper.SeedCache.semesterLabel(
                            ClassHelper.SeedCache.codeOf(next.get(0).semester))));
        }
        for (TeachingAssignment a : next) {
            addClassCard(binding.listNext, a, true);
        }

        if (active.isEmpty()) {
            binding.cardClassesState.setVisibility(View.VISIBLE);
            if (assignments == null) {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.LOADING, binding.txtClassesLoading,
                        binding.emptyClasses, binding.listClasses);
            } else {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.EMPTY, binding.txtClassesLoading, binding.emptyClasses,
                        binding.listClasses);
            }
            return;
        }
        binding.cardClassesState.setVisibility(View.GONE);
        binding.listClasses.setVisibility(View.VISIBLE);
        for (TeachingAssignment a : active) {
            addClassCard(binding.listClasses, a, true);
        }
    }

    /** One class card. */
    private void addClassCard(LinearLayout list, TeachingAssignment a, boolean editable) {
        Course course = ClassHelper.SeedCache.course(a.courseId);
        ItemClassCardBinding card = ItemClassCardBinding.inflate(getLayoutInflater(), list, false);
        if (course != null && course.hasRealCode()) {
            card.classCode.setText(course.code);
        } else {
            card.classCode.setVisibility(View.GONE); // "TBC": show the name only
        }
        if (course != null) {
            card.className.setText(course.name);
        } else {
            card.className.setText(a.courseId);
        }
        card.classGroup.setText(getString(R.string.group_label, a.groupId));
        if (list == binding.listPrevious) { // The other lists have their semester above them
            card.classSemester.setVisibility(View.VISIBLE);
            card.classSemester.setText(a.semester);
        }
        Integer count = groupCounts.get(a.groupId);
        if (count == null) {
            card.classCount.setText(getString(R.string.dash));
        } else {
            card.classCount.setText(getResources().getQuantityString(R.plurals.students_count, count,
                    count));
        }
        card.getRoot().setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClassDetailActivity.open(requireContext(), a.courseId, a.groupId);
            }
        });
        if (editable) {
            card.btnClassEdit.setVisibility(View.VISIBLE);
        } else {
            card.btnClassEdit.setVisibility(View.GONE);
        }
        card.btnClassEdit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AddTeachingClassActivity.openToEdit(requireContext(), a);
            }
        });
        card.btnClassSummary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SemesterSummaryActivity.open(requireContext(), a.courseId, a.groupId, a.semester);
            }
        });
        card.btnClassRemove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmRemove(a, course);
            }
        });
        list.addView(card.getRoot());
    }

    /** "Remove ICT600 · CDCS2405A from your teaching classes? */
    private void confirmRemove(TeachingAssignment a, @Nullable Course course) {
        String name;
        if (course == null) {
            name = a.courseId;
        } else if (course.hasRealCode()) {
            name = course.code;
        } else {
            name = course.name;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.teach_remove_confirm, name, a.groupId))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.teach_remove, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String uid = FirebaseAuth.getInstance().getUid();
                        if (uid == null) return;
                        // Only the assignment goes; past sessions keep their own groups.
                        ClassHelper.Teaching.remove(uid, a.key(), new Callback<Void>() {
                            @Override
                            public void onSuccess(Void unused) {
                                // The live listener redraws the list.
                            }

                            @Override
                            public void onError(String message) {
                                showError(message);
                            }
                        });
                    }
                })
                .show();
    }

    /** One card per club. */
    private void renderClubs() {
        binding.listClubs.removeAllViews();
        if (clubIds == null || clubIds.isEmpty()) {
            if (clubIds == null) {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.LOADING, binding.txtClubsLoading, binding.emptyClubs,
                        binding.listClubs);
            } else {
                ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.EMPTY, binding.txtClubsLoading, binding.emptyClubs,
                        binding.listClubs);
            }
            return;
        }
        ScreenHelper.Ui.showListState(ScreenHelper.Ui.ListState.CONTENT, binding.txtClubsLoading, binding.emptyClubs,
                binding.listClubs);
        for (String id : clubIds) {
            Club club = ClassHelper.SeedCache.club(id);
            ItemClubRowBinding row = ItemClubRowBinding.inflate(getLayoutInflater(),
                    binding.listClubs, false);
            if (club != null) {
                row.clubShort.setText(club.shortName);
            } else {
                row.clubShort.setText(id);
            }
            if (club != null) {
                row.clubName.setText(club.name);
            } else {
                row.clubName.setText("");
            }
            Integer count = clubCounts.get(id);
            row.clubBadge.setVisibility(View.VISIBLE);
            if (count == null) {
                row.clubBadge.setText(getString(R.string.dash));
            } else {
                row.clubBadge.setText(getResources().getQuantityString(R.plurals.members_count,
                        count, count));
            }
            ScreenHelper.Ui.addRow(binding.listClubs, row.getRoot());
        }
    }

    /** Shows an error message. */
    private void showError(String message) {
        if (binding != null) {
            ScreenHelper.Refresh.done(binding.swipeRefresh);
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
