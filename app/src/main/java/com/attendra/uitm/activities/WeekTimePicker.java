package com.attendra.uitm.activities;

import android.content.Context;
import android.text.format.DateFormat;
import android.view.View;

import androidx.fragment.app.FragmentManager;

import com.attendra.uitm.R;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.datepicker.MaterialPickerOnPositiveButtonClickListener;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * [Edit] for ONE week of a "Repeat weekly" session: the normal date picker, then the opening time,
 * then the closing time. Used on the Time step and in History (Upcoming).
 */
public final class WeekTimePicker {

    /** Answers the new start and end (milliseconds). Nothing is answered if a picker is cancelled. */
    public interface Listener {
        void onPicked(long start, long end);
    }

    private static final String TAG = "weekEdit";

    private WeekTimePicker() {
    }

    /** STEP 1: the date of this week. */
    public static void show(Context context, FragmentManager fm, long start, long end,
                            Listener listener) {
        if (fm.findFragmentByTag(TAG) != null) return; // Already open
        // MaterialDatePicker works in UTC: same calendar date at UTC midnight, and back again.
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(start);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH));

        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.when_date)
                .setSelection(utc.getTimeInMillis())
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.from(
                                MaterialDatePicker.todayInUtcMilliseconds())).build())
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
                pickOpens(context, fm, day.getTimeInMillis(), minuteOf(start), minuteOf(end),
                        listener);
            }
        });
        picker.show(fm, TAG);
    }

    /** STEP 2: the opening time. */
    private static void pickOpens(Context context, FragmentManager fm, long day, int startMinute,
                                  int endMinute, Listener listener) {
        MaterialTimePicker picker = timePicker(context, startMinute, R.string.when_opens);
        picker.addOnPositiveButtonClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int opens = picker.getHour() * 60 + picker.getMinute();
                // Keep the same length when the opening time moves.
                int length = Math.max(endMinute - startMinute, 5);
                int closes = Math.min(opens + length, 24 * 60 - 1);
                pickCloses(context, fm, day, opens, closes, listener);
            }
        });
        picker.show(fm, TAG);
    }

    /** STEP 3: the closing time, then answer. */
    private static void pickCloses(Context context, FragmentManager fm, long day, int opens,
                                   int closes, Listener listener) {
        MaterialTimePicker picker = timePicker(context, closes, R.string.when_closes);
        picker.addOnPositiveButtonClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int picked = picker.getHour() * 60 + picker.getMinute();
                listener.onPicked(day + opens * 60_000L, day + picked * 60_000L);
            }
        });
        picker.show(fm, TAG);
    }

    /** A 12 or 24 hour time picker, like the phone's clock. */
    private static MaterialTimePicker timePicker(Context context, int minute, int title) {
        int timeFormat = TimeFormat.CLOCK_12H;
        if (DateFormat.is24HourFormat(context)) {
            timeFormat = TimeFormat.CLOCK_24H;
        }
        return new MaterialTimePicker.Builder()
                .setTimeFormat(timeFormat)
                .setHour(minute / 60)
                .setMinute(minute % 60)
                .setTitleText(title)
                .build();
    }

    /** Minutes after midnight. */
    private static int minuteOf(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }
}
