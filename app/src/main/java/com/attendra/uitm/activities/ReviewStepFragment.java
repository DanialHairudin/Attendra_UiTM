package com.attendra.uitm.activities;

import com.attendra.uitm.helpers.ScreenHelper;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.databinding.ReviewStepPageBinding;
import com.attendra.uitm.databinding.ItemInfoRowBinding;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.helpers.ClassHelper;
import com.attendra.uitm.helpers.DateHelper;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

/** Session Review Page: everything in one place, then "Start session". */
public class ReviewStepFragment extends BaseStepFragment {

    private ReviewStepPageBinding binding;
    private boolean starting;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = ReviewStepPageBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        CreateSessionViewModel vm = vm();
        Session s = vm.toSession();

        binding.txtTypeBadge.setText(ScreenHelper.SessionTypes.name(s.type));
        binding.txtTitle.setText(s.title);
        binding.txtSubtitle.setText(subtitle(s));

        String students;
        if (s.isClub()) {
            students = getResources().getQuantityString(R.plurals.members_count, vm.eligibleCount,
                    vm.eligibleCount);
        } else {
            students = getResources().getQuantityString(R.plurals.students_count, vm.eligibleCount,
                    vm.eligibleCount);
        }
        if (s.isClub()) {
            addRow(R.string.review_who, ScreenHelper.SessionText.join(ScreenHelper.SessionText.course(s), students));
        } else {
            addRow(R.string.review_who, ScreenHelper.SessionText.join(ScreenHelper.SessionText.groups(s), students));
        }
        addRow(R.string.review_where, ScreenHelper.SessionText.room(requireContext(), s));
        if ("pin".equals(s.where)) {
            addRow(R.string.review_geofence, getString(R.string.review_geofence_pin, s.radius));
        } else {
            addRow(R.string.review_geofence, getString(R.string.review_geofence_building, s.building,
                    s.radius));
        }
        long firstStart = s.start;
        long firstEnd = s.end;
        if (vm.repeatWeekly) {
            // The first week that has a class (Week 1 may be unticked or edited).
            firstStart = vm.tickedWeeks().get(0).start;
            firstEnd = vm.tickedWeeks().get(0).end;
        }
        addRow(R.string.review_time, ScreenHelper.SessionText.join(DateHelper.Formats.shortDate(firstStart),
                DateHelper.Formats.timeRange(firstStart, firstEnd)));
        addRow(R.string.review_late, getResources().getQuantityString(R.plurals.review_late_value,
                vm.lateMinutes, vm.lateMinutes,
                DateHelper.Formats.time(firstStart + vm.lateMinutes * 60_000L)));

        if (vm.repeatWeekly) {
            addRow(R.string.review_repeat, repeatText(requireContext(), vm.weeks));
        }

        binding.txtNotify.setText(getResources().getQuantityString(R.plurals.review_notify,
                vm.eligibleCount, vm.eligibleCount));
    }

    /** "13 sessions will be created: Week 1, 2, ..., 7, 9, ... 14 (Week 8 skipped)". */
    public static String repeatText(Context c, List<DateHelper.RecurringWeeks.Week> weeks) {
        List<DateHelper.RecurringWeeks.Week> ticked = DateHelper.RecurringWeeks.ticked(weeks);
        String text = c.getResources().getQuantityString(R.plurals.review_repeat_value,
                ticked.size(), ticked.size(), DateHelper.RecurringWeeks.numbers(ticked));
        List<Integer> skipped = DateHelper.RecurringWeeks.skipped(weeks);
        if (!skipped.isEmpty()) {
            text = text + " " + c.getResources().getQuantityString(
                    R.plurals.review_repeat_skipped, skipped.size(), DateHelper.RecurringWeeks.join(skipped));
        }
        return text;
    }

    /** "ICT602 · Mobile Technology and Development", or the club's full name. */
    private String subtitle(Session s) {
        if (s.isClub()) {
            com.attendra.uitm.model.Club c = ClassHelper.SeedCache.club(s.clubId);
            if (c != null) {
                return c.name;
            }
            return s.clubId;
        }
        Course c = ClassHelper.SeedCache.course(s.courseId);
        if (c != null) {
            return c.label();
        }
        return s.courseId;
    }

    /** Adds one row to the summary. */
    private void addRow(@StringRes int label, String value) {
        ItemInfoRowBinding row = ItemInfoRowBinding.inflate(getLayoutInflater(),
                binding.listSummary, false);
        row.infoLabel.setText(label);
        row.infoValue.setText(value);
        row.infoValue.setGravity(android.view.Gravity.START);
        ScreenHelper.Ui.addRow(binding.listSummary, row.getRoot());
    }

    @Override
    public int stepNumber() {
        return 5;
    }

    @Override
    public int continueLabel() {
        return R.string.start_session;
    }

    @Override
    protected boolean canContinue() {
        return !starting;
    }

    @Override
    public void onContinue() {
        if (starting) return;
        CreateSessionViewModel vm = vm();
        // The page may have stayed open past the closing time.
        long firstEnd = vm.endTime();
        if (vm.repeatWeekly) {
            firstEnd = vm.tickedWeeks().get(0).end; // The first week that has a class
        }
        if (firstEnd <= System.currentTimeMillis()) {
            Snackbar.make(binding.getRoot(), R.string.when_error_past, Snackbar.LENGTH_LONG).show();
            return;
        }
        starting = true;
        host().setContinueEnabled(false);
        host().setContinueText(R.string.starting_session);

        Session s = vm.toSession();
        String title = getString(R.string.notify_title, s.title);
        String body = ScreenHelper.SessionText.join(ScreenHelper.SessionText.course(s),
                ScreenHelper.SessionText.room(requireContext(), s),
                getString(R.string.notify_body_time, DateHelper.Formats.timeRange(s.start, s.end)));
        Callback<String> answer = new Callback<String>() {
            @Override
            public void onSuccess(String sessionId) {
                if (getActivity() == null) return;
                if (vm.repeatWeekly) {
                    int count = vm.tickedWeeks().size();
                    Toast.makeText(requireContext(), getString(R.string.weekly_created, count),
                            Toast.LENGTH_LONG).show();
                }
                // Weekly sessions that start later: nothing to monitor yet.
                if (!vm.repeatWeekly || startsNow(vm)) {
                    LiveMonitorActivity.open(requireActivity(), sessionId);
                }
                requireActivity().finish();
            }

            @Override
            public void onError(String message) {
                starting = false;
                if (binding == null) return;
                host().setContinueText(R.string.start_session);
                host().setContinueEnabled(true);
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
            }
        };
        if (vm.repeatWeekly) {
            // Each week adds its own "Check in ..." time to this start.
            String bodyStart = ScreenHelper.SessionText.join(ScreenHelper.SessionText.course(s),
                    ScreenHelper.SessionText.room(requireContext(), s));
            new SessionHelper.Sessions().createSeries(s, vm.weeks, title, bodyStart, answer);
        } else {
            new SessionHelper.Sessions().create(s, title, body, answer);
        }
    }

    /** True if the first weekly session is open already. */
    private boolean startsNow(CreateSessionViewModel vm) {
        return vm.tickedWeeks().get(0).start <= System.currentTimeMillis();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
