package com.attendra.uitm.activities;

import com.attendra.uitm.helpers.ScreenHelper;

import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.attendra.uitm.R;
import com.attendra.uitm.databinding.ItemWeekRowBinding;
import com.attendra.uitm.databinding.WhenStepPageBinding;
import com.attendra.uitm.helpers.DateHelper;
import com.attendra.uitm.model.Semester;
import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.datepicker.MaterialPickerOnPositiveButtonClickListener;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Step 4, Session Time Page: date, opening time, closing time, and the "Mark as late after" chips
 * (5, 10, 15, 30 min).
 */
public class WhenStepFragment extends BaseStepFragment {

    private static final int[] LATE_CHOICES = {5, 10, 15, 30};

    private WhenStepPageBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = WhenStepPageBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.inputDate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDate();
            }
        });
        binding.inputStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(true);
            }
        });
        binding.inputEnd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTime(false);
            }
        });

        for (int minutes : LATE_CHOICES) {
            Chip chip = new Chip(requireContext()); // Widget.Attendra.Pill from the theme
            chip.setText(getString(R.string.minutes_short, minutes));
            chip.setCheckable(true);
            chip.setSaveEnabled(false); // The ViewModel keeps the choice
            chip.setChecked(vm().lateMinutes == minutes);
            chip.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean checked) {
                    if (checked) {
                        vm().lateMinutes = minutes;
                        render();
                    }
                }
            });
            binding.chipsLate.addView(chip);
        }
        setUpRepeat();
        vm().suggestDay();
        render();
    }

    // ---------------------------------------------------------------- repeat weekly

    /** The "Repeat weekly" switch. The number of weeks comes from the semester calendar. */
    private void setUpRepeat() {
        // SECTION 1: the switch
        binding.switchRepeat.setSaveEnabled(false); // The ViewModel keeps the choice
        binding.switchRepeat.setChecked(vm().repeatWeekly);
        binding.switchRepeat.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                vm().repeatWeekly = checked;
                render();
            }
        });
    }

    /**
     * The semester line, "Weeks 1-10 have passed", then one row per future week:
     * [x] Week 12   Mon 14 Dec 2026   10:00 PM - 11:00 PM   [Edit], or a grey break row.
     */
    private void renderRepeat() {
        CreateSessionViewModel vm = vm();
        if (!vm.repeatWeekly) {
            binding.layoutDate.setHint(R.string.when_date);
            binding.groupRepeat.setVisibility(View.GONE);
            return;
        }
        binding.groupRepeat.setVisibility(View.VISIBLE);

        // SECTION 1: which semester, and how many weeks have passed
        Semester sem = vm.semester();
        if (sem != null) {
            binding.layoutDate.setHint(R.string.repeat_first_date);
            binding.txtRepeatSemester.setText(getString(R.string.repeat_semester,
                    DateHelper.SemesterUtil.monthsOf(sem)));
        } else {
            // No semester dates: the old list (Week 1 = the chosen date, 14 weeks)
            binding.layoutDate.setHint(R.string.repeat_week1_date);
            binding.txtRepeatSemester.setText(R.string.repeat_semester_not_set);
        }
        if (vm.lastPassedWeek == 1) {
            binding.txtWeeksPassed.setVisibility(View.VISIBLE);
            binding.txtWeeksPassed.setText(R.string.repeat_passed_one);
        } else if (vm.lastPassedWeek > 1) {
            binding.txtWeeksPassed.setVisibility(View.VISIBLE);
            binding.txtWeeksPassed.setText(getString(R.string.repeat_passed_many, vm.lastPassedWeek));
        } else {
            binding.txtWeeksPassed.setVisibility(View.GONE);
        }

        // SECTION 2: draw the rows (render() rebuilt them; ticks and edits are kept)
        binding.listWeeks.removeAllViews();
        for (DateHelper.RecurringWeeks.Week week : vm.weeks) {
            ItemWeekRowBinding row = ItemWeekRowBinding.inflate(getLayoutInflater(),
                    binding.listWeeks, false);

            if (week.isBreak) {
                // STEP 0: a break week: grey, no number, can't be ticked or edited
                String label = week.breakLabel;
                if (label == null || label.isEmpty()) {
                    label = getString(R.string.repeat_break_default);
                }
                // "Mid-semester break - no class" with the date on the line below
                String day = new SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH)
                        .format(new Date(week.start));
                row.weekCheck.setText(getString(R.string.repeat_break_row, label) + "\n" + day);
                row.weekCheck.setSaveEnabled(false);
                row.weekCheck.setChecked(false);
                row.weekCheck.setEnabled(false);
                row.weekWhen.setVisibility(View.GONE);
                row.weekEdit.setVisibility(View.GONE);
                row.getRoot().setAlpha(0.5f);
                binding.listWeeks.addView(row.getRoot());
                continue;
            }

            // STEP 1: the tick. Untick = no class that week, but the number stays.
            row.weekCheck.setText(getString(R.string.repeat_week, week.weekNo));
            row.weekCheck.setSaveEnabled(false);
            row.weekCheck.setChecked(week.ticked);
            row.weekCheck.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean checked) {
                    week.ticked = checked;
                    renderError();
                    renderSummary();
                }
            });

            // STEP 2: "Mon 12 Oct 2026 / 10:00 AM - 12:00 PM", plus "(changed)" after Edit
            String when = getString(R.string.repeat_week_when,
                    new SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH)
                            .format(new Date(week.start)),
                    DateHelper.Formats.timeRange(week.start, week.end));
            if (week.changed) {
                when = getString(R.string.repeat_week_changed, when);
            }
            row.weekWhen.setText(when);

            // STEP 3: [Edit] moves this ONE week (e.g. a replacement class)
            row.weekEdit.setContentDescription(getString(R.string.week_edit) + " "
                    + getString(R.string.repeat_week, week.weekNo));
            row.weekEdit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editWeek(week.weekNo, week.start, week.end);
                }
            });
            binding.listWeeks.addView(row.getRoot());
        }
        renderSummary();
    }

    /** Opens the date and time pickers for one week, then marks it "(changed)". */
    private void editWeek(int weekNo, long start, long end) {
        ScreenHelper.WeekTimePicker.show(requireContext(), getParentFragmentManager(), start, end,
                new ScreenHelper.WeekTimePicker.Listener() {
                    @Override
                    public void onPicked(long newStart, long newEnd) {
                        if (binding == null) return;
                        if (newEnd <= newStart) {
                            Snackbar.make(binding.getRoot(), R.string.week_edit_order,
                                    Snackbar.LENGTH_LONG).show();
                            return;
                        }
                        DateHelper.RecurringWeeks.edit(vm().weeks, weekNo, newStart, newEnd);
                        render();
                    }
                });
    }

    /** "13 sessions will be created: Week 1, 2, ... (Week 8 skipped)". */
    private void renderSummary() {
        CreateSessionViewModel vm = vm();
        if (vm.weeks.isEmpty()) {
            binding.txtRepeatSummary.setText(R.string.repeat_no_weeks_left);
        } else if (vm.tickedWeeks().isEmpty()) {
            binding.txtRepeatSummary.setText(R.string.repeat_too_few);
        } else {
            binding.txtRepeatSummary.setText(ReviewStepFragment.repeatText(requireContext(),
                    vm.weeks));
        }
        if (isAdded() && getView() != null) {
            refreshContinue();
        }
    }

    // ---------------------------------------------------------------- pickers

    /** Opens the date picker. */
    private void pickDate() {
        if (getParentFragmentManager().findFragmentByTag("date") != null) return;
        // MaterialDatePicker works in UTC: convert our local midnight to the same calendar date at
        // UTC midnight, and back again when a date is chosen.
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(vm().day);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH));
        long todayUtc = MaterialDatePicker.todayInUtcMilliseconds();

        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.when_date)
                .setSelection(utc.getTimeInMillis())
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.from(todayUtc)).build())
                .build();
        picker.addOnPositiveButtonClickListener(new MaterialPickerOnPositiveButtonClickListener<Long>() {
            @Override
            public void onPositiveButtonClick(Long selection) {
                Calendar picked = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                picked.setTimeInMillis(selection);
                Calendar day = Calendar.getInstance();
                day.clear();
                day.set(picked.get(Calendar.YEAR), picked.get(Calendar.MONTH),
                        picked.get(Calendar.DAY_OF_MONTH));
                vm().day = day.getTimeInMillis();
                vm().dayPicked = true;
                render();
            }
        });
        picker.show(getParentFragmentManager(), "date");
    }

    /** Opens the time picker for the start or end time. */
    private void pickTime(boolean start) {
        if (getParentFragmentManager().findFragmentByTag("time") != null) return;
        int minute = vm().endMinute;
        int titleText = R.string.when_closes;
        if (start) {
            minute = vm().startMinute;
            titleText = R.string.when_opens;
        }
        int timeFormat = TimeFormat.CLOCK_12H;
        if (DateFormat.is24HourFormat(requireContext())) {
            timeFormat = TimeFormat.CLOCK_24H;
        }
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(timeFormat)
                .setHour(minute / 60)
                .setMinute(minute % 60)
                .setTitleText(titleText)
                .build();
        picker.addOnPositiveButtonClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int picked = picker.getHour() * 60 + picker.getMinute();
                if (start) {
                    // Keep the same length when the opening time moves.
                    int length = vm().endMinute - vm().startMinute;
                    vm().startMinute = picked;
                    if (length > 0) {
                        vm().endMinute = Math.min(picked + length, 24 * 60 - 1);
                    }
                } else {
                    vm().endMinute = picked;
                }
                render();
            }
        });
        picker.show(getParentFragmentManager(), "time");
    }

    // ------------------------------------------------------------------ render

    /** Draws the page again. */
    private void render() {
        if (binding == null) return;
        CreateSessionViewModel vm = vm();
        vm.refreshWeeks(); // The date, the times or the time now may have changed
        binding.inputDate.setText(new SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH)
                .format(new Date(vm.day)));
        binding.inputStart.setText(DateHelper.Formats.time(vm.startTime()));
        binding.inputEnd.setText(DateHelper.Formats.time(vm.endTime()));

        renderError();
        renderRepeat();
        binding.txtTimeNote.setText(getString(R.string.when_note,
                DateHelper.Formats.time(vm.lateAfterTime()), DateHelper.Formats.time(vm.endTime())));
        if (isAdded() && getView() != null) {
            refreshContinue();
        }
    }

    /** Shows the first broken rule under the times, or hides the message. */
    private void renderError() {
        String error = timeError();
        if (error == null) {
            binding.txtTimeError.setVisibility(View.GONE);
        } else {
            binding.txtTimeError.setVisibility(View.VISIBLE);
            binding.txtTimeError.setText(error);
        }
    }

    /** The first rule that is broken, or null if the times are fine. */
    @Nullable
    private String timeError() {
        CreateSessionViewModel vm = vm();
        long now = System.currentTimeMillis();
        if (vm.endMinute <= vm.startMinute) return getString(R.string.when_error_order);
        if (!vm.repeatWeekly) {
            if (vm.endTime() <= now) return getString(R.string.when_error_past);
            if (vm.lateAfterTime() >= vm.endTime()) return getString(R.string.when_error_late);
            return null;
        }
        // Repeat weekly: check every ticked week (each may have its own time after Edit).
        for (DateHelper.RecurringWeeks.Week w : vm.tickedWeeks()) {
            if (w.end <= now) return getString(R.string.repeat_week_over, w.weekNo);
            if (vm.lateAfterIn(w) >= w.end) return getString(R.string.repeat_week_late, w.weekNo);
        }
        return null;
    }

    @Override
    public int stepNumber() {
        return 4;
    }

    @Override
    public int continueLabel() {
        return R.string.when_review;
    }

    @Override
    protected boolean canContinue() {
        if (vm().repeatWeekly && vm().tickedWeeks().isEmpty()) return false;
        return timeError() == null;
    }

    @Override
    public void onContinue() {
        render(); // Time may have passed while the page was open
        if (canContinue()) {
            host().showStep(new ReviewStepFragment());
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
