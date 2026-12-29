package com.attendra.uitm.helpers;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Filter;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.attendra.uitm.R;
import com.attendra.uitm.activities.LecturerMainActivity;
import com.attendra.uitm.activities.PhoneCheckActivity;
import com.attendra.uitm.activities.PreferredNameActivity;
import com.attendra.uitm.activities.SplashActivity;
import com.attendra.uitm.activities.StudentMainActivity;
import com.attendra.uitm.databinding.ItemAttendeeRowBinding;
import com.attendra.uitm.databinding.ViewEmptyBinding;
import com.attendra.uitm.model.Attempt;
import com.attendra.uitm.model.Attendance;
import com.attendra.uitm.model.AttendanceRecord;
import com.attendra.uitm.model.Club;
import com.attendra.uitm.model.Course;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.model.Venue;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.datepicker.MaterialPickerOnPositiveButtonClickListener;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * Small pieces shared by the screens: list cards and dialogs (Ui), student rows and chips (AttendeeText), session texts (SessionText), swipe to dismiss (SwipeToDismiss), the location permission (LocationPermission), dropdown menus (DropdownAdapter), going to the right home screen (HomeRouter), session type names (SessionTypes), editing one week's time (WeekTimePicker), the delete-session dialog (DeleteSessionDialog) and swipe down to refresh (Refresh).
 */
public final class ScreenHelper {

    private ScreenHelper() {
    }

    // ============================================================
    // SECTION: Ui (was activities/Ui.java)
    // ============================================================

    /** Small helpers shared by the dashboard, Classes, Settings and Profile screens. */
    public static final class Ui {
    
        private Ui() {
        }
    
        /** The three states of a list card. */
        public enum ListState { LOADING, EMPTY, CONTENT }
    
        /** Shows one of: the "Loading…" text, the empty-state message, or the list. */
        public static void showListState(ListState state, View loading, ViewEmptyBinding empty,
                                         View list) {
            if (state == ListState.LOADING) {
                loading.setVisibility(View.VISIBLE);
            } else {
                loading.setVisibility(View.GONE);
            }
            if (state == ListState.EMPTY) {
                empty.getRoot().setVisibility(View.VISIBLE);
            } else {
                empty.getRoot().setVisibility(View.GONE);
            }
            if (state == ListState.CONTENT) {
                list.setVisibility(View.VISIBLE);
            } else {
                list.setVisibility(View.GONE);
            }
        }
    
        /** Fills the "Empty State Page" style message inside a card. */
        public static void setEmpty(ViewEmptyBinding empty, @DrawableRes int icon,
                                    @StringRes int title, @StringRes int body) {
            empty.emptyIcon.setImageResource(icon);
            empty.emptyTitle.setText(title);
            empty.emptyBody.setText(body);
        }
    
        /** Adds a row to a list card. */
        public static void addRow(LinearLayout list, View row) {
            if (list.getChildCount() > 0) {
                View line = new View(list.getContext());
                line.setBackgroundColor(ContextCompat.getColor(list.getContext(), R.color.line));
                list.addView(line, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(list.getContext(), 1)));
            }
            list.addView(row);
        }
    
        /** A gold badge (e.g. a club's short name) for a horizontal row of badges. */
        public static TextView goldBadge(LinearLayout parent, CharSequence text) {
            TextView badge = (TextView) LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_badge_gold, parent, false);
            badge.setText(text);
            if (parent.getChildCount() > 0) {
                ((LinearLayout.LayoutParams) badge.getLayoutParams()).setMarginStart(
                        dp(parent.getContext(), 8));
            }
            parent.addView(badge);
            return badge;
        }
    
        /** Colours a badge: text in `color`, background in the matching 12% tint. */
        public static void tintBadge(TextView badge, @ColorRes int color, @ColorRes int tint) {
            Context c = badge.getContext();
            badge.setTextColor(ContextCompat.getColor(c, color));
            badge.setBackgroundTintList(ContextCompat.getColorStateList(c, tint));
        }
    
        /** "Good morning/afternoon/evening, {name}" from the phone's current hour. */
        public static String greeting(Context c, String name, long now) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            int res;
            if (hour < 12) {
                res = R.string.greeting_morning;
            } else if (hour < 18) {
                res = R.string.greeting_afternoon;
            } else {
                res = R.string.greeting_evening;
            }
            return c.getString(res, name);
        }
    
        /** Changes dp to pixels. */
        public static int dp(Context c, int dp) {
            return Math.round(dp * c.getResources().getDisplayMetrics().density);
        }
    }

    // ============================================================
    // SECTION: AttendeeText (was activities/AttendeeText.java)
    // ============================================================

    /** Rows and chips for students on the Live Monitor and the Session Report. */
    public static final class AttendeeText {
    
        private AttendeeText() {
        }
    
        /** Present (green), Late (orange), Absent (grey), Not yet (grey) or Rejected (red). */
        public static void statusChip(android.widget.TextView chip, @Nullable String status) {
            if (Attendance.PRESENT.equals(status)) {
                chip.setText(R.string.status_present);
                Ui.tintBadge(chip, R.color.present, R.color.present_tint);
            } else if (Attendance.LATE.equals(status)) {
                chip.setText(R.string.status_late);
                Ui.tintBadge(chip, R.color.late, R.color.late_tint);
            } else if (Attendance.ABSENT.equals(status)) {
                chip.setText(R.string.status_absent);
                Ui.tintBadge(chip, R.color.absent, R.color.absent_tint);
            } else {
                chip.setText(R.string.status_not_yet);
                Ui.tintBadge(chip, R.color.absent, R.color.absent_tint);
            }
        }
    
        /** One student row. */
        public static View addStudent(LinearLayout list, SessionHelper.SessionAttendanceWatcher.Person p,
                                      @Nullable AttendanceRecord r) {
            Context c = list.getContext();
            ItemAttendeeRowBinding row = ItemAttendeeRowBinding.inflate(
                    android.view.LayoutInflater.from(c), list, false);
            row.rowAvatar.setText(TextHelper.Names.initials(p.name));
            row.rowName.setText(p.name);
            String meta;
            if (r == null) {
                meta = SessionText.join(p.studentId, p.groupId);
            } else if (AttendanceRecord.METHOD_MANUAL.equals(r.method)) {
                if (r.reason == null) {
                    meta = SessionText.join(p.studentId, DateHelper.Formats.time(r.time),
                            c.getString(R.string.manual_meta, ""));
                } else {
                    meta = SessionText.join(p.studentId, DateHelper.Formats.time(r.time),
                            c.getString(R.string.manual_meta, r.reason));
                }
            } else if (AttendanceRecord.METHOD_AUTO.equals(r.method)) {
                meta = SessionText.join(p.studentId, p.groupId);
            } else {
                if (r.distance == null) {
                    meta = SessionText.join(p.studentId, DateHelper.Formats.time(r.time), null);
                } else {
                    meta = SessionText.join(p.studentId, DateHelper.Formats.time(r.time), meters(c, r.distance));
                }
            }
            row.rowMeta.setText(meta);
            if (r == null) {
                statusChip(row.rowChip, null);
            } else {
                statusChip(row.rowChip, r.status);
            }
            Ui.addRow(list, row.getRoot());
            return row.getRoot();
        }
    
        /** One rejected attempt: "9:05 AM · 214 m away" with a red reason chip. */
        public static View addRejected(LinearLayout list, SessionHelper.SessionAttendanceWatcher.Person p,
                                       Attempt a) {
            Context c = list.getContext();
            ItemAttendeeRowBinding row = ItemAttendeeRowBinding.inflate(
                    android.view.LayoutInflater.from(c), list, false);
            row.rowAvatar.setText(TextHelper.Names.initials(p.name));
            if (p.name.isEmpty()) {
                row.rowName.setText(a.uid);
            } else {
                row.rowName.setText(p.name);
            }
            if (a.distance == null) {
                row.rowMeta.setText(SessionText.join(DateHelper.Formats.time(a.time), null));
            } else {
                row.rowMeta.setText(SessionText.join(DateHelper.Formats.time(a.time),
                        c.getString(R.string.meters_away, (int) Math.round(a.distance))));
            }
            row.rowChip.setText(reasonLabel(a.reason));
            Ui.tintBadge(row.rowChip, R.color.rejected, R.color.rejected_tint);
            Ui.addRow(list, row.getRoot());
            return row.getRoot();
        }
    
        /** MOCK_LOCATION → "Mock location", OUTSIDE_RADIUS → "Outside". */
        public static int reasonLabel(@Nullable String reason) {
            if (Attempt.REASON_MOCK.equals(reason)) return R.string.reason_mock;
            if (Attempt.REASON_OUTSIDE.equals(reason)) return R.string.reason_outside;
            return R.string.status_rejected;
        }
    
        /** "12 m". */
        private static String meters(Context c, double m) {
            return c.getString(R.string.meters, (int) Math.round(m));
        }
    }

    // ============================================================
    // SECTION: SessionText (was activities/SessionText.java)
    // ============================================================

    /** Turns a Session into the short texts the dashboards show. */
    public static final class SessionText {
    
        private SessionText() {
        }
    
        /** Course code ("ICT602"), or the course name when the code is TBC, or the club's short name. */
        public static String course(Session s) {
            if (s.isClub()) {
                Club club = ClassHelper.SeedCache.club(s.clubId);
                if (club != null) {
                    return club.shortName;
                }
                return nullToEmpty(s.clubId);
            }
            Course course = ClassHelper.SeedCache.course(s.courseId);
            if (course == null) return nullToEmpty(s.courseId);
            if (course.hasRealCode()) {
                return course.code;
            }
            return course.name;
        }
    
        /** "Week 3 of 14", or null if the session does not repeat. */
        public static String week(Context c, Session s) {
            if (s.seriesId == null) return null;
            return c.getString(R.string.week_n_of_m, s.weekNo, s.weekTotal);
        }
    
        /** "CDCS2405A, B, C" (empty for club sessions). */
        public static String groups(Session s) {
            return DateHelper.Formats.groups(s.groupIds());
        }
    
        /** Where it happens: "DK1, CS1 1st floor" for a room. */
        public static String room(Context c, Session s) {
            if ("pin".equals(s.where)) {
                if (s.placeName != null && !s.placeName.isEmpty()) {
                    return s.placeName;
                }
                return c.getString(R.string.room_pin);
            }
            Venue v = ClassHelper.SeedCache.venue(s.venueId);
            if (v == null) return nullToEmpty(s.building);
            String place;
            if (v.floor == null || v.floor.isEmpty()) {
                place = v.building;
            } else {
                place = c.getString(R.string.building_floor, v.building, v.floor);
            }
            return c.getString(R.string.room_in_building, v.name, place);
        }
    
        /** Joins the non-empty parts with " - ". */
        public static String join(String... parts) {
            StringBuilder sb = new StringBuilder();
            for (String p : parts) {
                if (p == null || p.isEmpty()) continue;
                if (sb.length() > 0) {
                    sb.append(" - ");
                }
                sb.append(p);
            }
            return sb.toString();
        }
    
        /** The icon for the session type. */
        @DrawableRes
        public static int icon(Session s) {
            if (Session.TYPE_TEST.equals(s.type)) return R.drawable.ic_clipboard;
            if (Session.TYPE_CLUB.equals(s.type)) return R.drawable.ic_star;
            if (Session.TYPE_SULAM.equals(s.type)) return R.drawable.ic_pin;
            return R.drawable.ic_book;
        }
    
        /**
         * Status chip for a list row: closed, or past its end time → "Closed" (grey), not started →
         * "Scheduled" (gold), otherwise "Live" (green).
         */
        public static void statusChip(TextView chip, Session s, long now) {
            if (!s.isOpen() || now >= s.end) {
                chip.setText(R.string.status_closed);
                Ui.tintBadge(chip, R.color.absent, R.color.absent_tint);
            } else if (now < s.start) {
                chip.setText(R.string.status_scheduled);
                Ui.tintBadge(chip, R.color.goldText, R.color.gold_tint);
            } else {
                chip.setText(R.string.status_live);
                Ui.tintBadge(chip, R.color.present, R.color.present_tint);
            }
        }
    
        /** "" instead of null. */
        private static String nullToEmpty(String s) {
            if (s == null) {
                return "";
            }
            return s;
        }
    }

    // ============================================================
    // SECTION: SwipeToDismiss (was activities/SwipeToDismiss.java)
    // ============================================================

    /** Swipe a list row left or right to dismiss it. */
    public static final class SwipeToDismiss {
    
        private SwipeToDismiss() {
        }
    
        /** Lets the user swipe this row away. */
        @SuppressLint("ClickableViewAccessibility") // Tap and long-press are still handled by the row
        public static void attach(View row, Runnable onDismiss) {
            int slop = ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
            float[] down = new float[2];
            boolean[] swiping = {false};
    
            row.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            down[0] = e.getRawX();
                            down[1] = e.getRawY();
                            swiping[0] = false;
                            return false; // Let the row see the press (ripple, click, long-press)
    
                        case MotionEvent.ACTION_MOVE: {
                            float dx = e.getRawX() - down[0];
                            float dy = e.getRawY() - down[1];
                            if (!swiping[0] && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                                swiping[0] = true;
                                // Stop the ScrollView from scrolling, and cancel the row's press.
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                                MotionEvent cancel = MotionEvent.obtain(e);
                                cancel.setAction(MotionEvent.ACTION_CANCEL);
                                v.onTouchEvent(cancel);
                                cancel.recycle();
                            }
                            if (!swiping[0]) return false;
                            v.setTranslationX(dx);
                            v.setAlpha(1f - Math.min(1f, Math.abs(dx) / v.getWidth()));
                            return true;
                        }
    
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL: {
                            if (!swiping[0]) return false;
                            swiping[0] = false;
                            float dx = v.getTranslationX();
                            if (e.getActionMasked() == MotionEvent.ACTION_UP
                                    && Math.abs(dx) > v.getWidth() / 3f) {
                                v.animate().translationX(Math.signum(dx) * v.getWidth()).alpha(0f)
                                        .setDuration(150).withEndAction(onDismiss).start();
                            } else {
                                v.animate().translationX(0f).alpha(1f).setDuration(150).start();
                            }
                            return true;
                        }
    
                        default:
                            return false;
                    }
                }
            });
        }
    }

    // ============================================================
    // SECTION: LocationPermission (was activities/LocationPermission.java)
    // ============================================================

    /**
     * Foreground location permission helpers, shared by the lecturer's "Use my location" button and
     * (later) the student's Check in screen, so both explain the permission the same way before
     * Android's own prompt appears.
     */
    public static final class LocationPermission {
    
        /** Pass this to a RequestMultiplePermissions launcher. */
        public static final String[] PERMISSIONS = {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        };
    
        private LocationPermission() {
        }
    
        /** True if the app may use the location. */
        public static boolean granted(Context c) {
            return ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }
    
        /** Explains why location is needed. */
        public static void explain(Context c, @StringRes int body, Runnable onContinue) {
            new MaterialAlertDialogBuilder(c)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(body)
                    .setPositiveButton(R.string.location_permission_continue, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            onContinue.run();
                        }
                    })
                    .setNegativeButton(R.string.location_permission_not_now, null)
                    .show();
        }
    }

    // ============================================================
    // SECTION: DropdownAdapter (was util/DropdownAdapter.java)
    // ============================================================

    /**
     * Adapter for the exposed dropdown menus (Programme, Part, Group). It shows a list of texts. The
     * page keeps its own list in the same order, so list.get(position) is the item that was tapped.
     */
    public static class DropdownAdapter extends ArrayAdapter<String> {
    
        private final List<String> labels;
    
        public DropdownAdapter(@NonNull Context context, @NonNull List<String> labels) {
            super(context, R.layout.item_dropdown, labels);
            this.labels = labels;
        }
    
        // Always lists every row, whatever text is already in the field.
        @NonNull
        @Override
        public Filter getFilter() {
            return new Filter() {
                @Override
                protected FilterResults performFiltering(CharSequence constraint) {
                    FilterResults results = new FilterResults();
                    results.values = labels;
                    results.count = labels.size();
                    return results;
                }
    
                @Override
                protected void publishResults(CharSequence constraint, FilterResults results) {
                    notifyDataSetChanged();
                }
            };
        }
    }

    // ============================================================
    // SECTION: HomeRouter (was util/HomeRouter.java)
    // ============================================================

    /** Sends the user to the right area of the app and clears the back stack. */
    public static final class HomeRouter {
    
        private HomeRouter() {
        }
    
        /**
         * Follows a verified user's route: the Preferred Name Page first if they have not picked a name
         * yet, otherwise their dashboard.
         */
        public static void open(Activity from, FirebaseHelper.Auth.Route route) {
            if (route.needsName) {
                Intent intent = PreferredNameActivity.firstTimeIntent(from, route.role);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                from.startActivity(intent);
                from.finish();
            } else {
                openHome(from, route.role);
            }
        }
    
        /** Lecturers go to their dashboard; students go through the phone check first. */
        public static void openHome(Activity from, String role) {
            if (Registration.ROLE_LECTURER.equals(role)) {
                openDashboard(from, role);
            } else {
                start(from, PhoneCheckActivity.class);
            }
        }
    
        /** Opens LecturerMain or StudentMain depending on roles/{uid}. */
        public static void openDashboard(Activity from, String role) {
            Class<?> target;
            if (Registration.ROLE_LECTURER.equals(role)) {
                target = LecturerMainActivity.class;
            } else {
                target = StudentMainActivity.class;
            }
            start(from, target);
        }
    
        /** Back to the splash screen, e.g. after signing out. */
        public static void openSplash(Activity from) {
            start(from, SplashActivity.class);
        }
    
        // NEW_TASK + CLEAR_TASK removes every screen behind the new one, so pressing Back on the home
        // screen can't return to Login (or Login to a home screen).
        private static void start(Activity from, Class<?> target) {
            Intent intent = new Intent(from, target);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            from.startActivity(intent);
            from.finish();
        }
    }

    // ============================================================
    // SECTION: SessionTypes (was activities/SessionTypes.java)
    // ============================================================

    /** Display names for the four session types. */
    public static final class SessionTypes {
    
        private SessionTypes() {
        }
    
        /** "Normal class", "Test", "SULAM / outside", "Club activity". */
        @StringRes
        public static int name(String type) {
            if (Session.TYPE_TEST.equals(type)) return R.string.type_test;
            if (Session.TYPE_SULAM.equals(type)) return R.string.type_sulam;
            if (Session.TYPE_CLUB.equals(type)) return R.string.type_club;
            return R.string.type_class;
        }
    
        /** Suggested session title, e.g. "%1$s class" → "ICT602 class". */
        @StringRes
        public static int titlePattern(String type) {
            if (Session.TYPE_TEST.equals(type)) return R.string.title_pattern_test;
            if (Session.TYPE_SULAM.equals(type)) return R.string.title_pattern_sulam;
            if (Session.TYPE_CLUB.equals(type)) return R.string.title_pattern_club;
            return R.string.title_pattern_class;
        }
    }

    // ============================================================
    // SECTION: WeekTimePicker (was activities/WeekTimePicker.java)
    // ============================================================

    /**
     * [Edit] for ONE week of a "Repeat weekly" session: the normal date picker, then the opening time,
     * then the closing time. Used on the Time step and in History (Upcoming).
     */
    public static final class WeekTimePicker {
    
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

    // ============================================================
    // SECTION: DeleteSessionDialog (was activities/DeleteSessionDialog.java)
    // ============================================================

    /**
     * "Delete Test 1 · ICT600 (13 Oct)?" confirm dialog, shared by the Session Report Page and the
     * Session History tab.
     */
    public static final class DeleteSessionDialog {

        public interface Listener {
            /** "Share CSV first": export the report before deciding. */
            void onShareCsvFirst();

            void onDeleted();

            void onError(String message);
        }

        private DeleteSessionDialog() {
        }

        /** Asks, then deletes the session. */
        public static void show(Context c, Session s, Listener listener) {
            String label = SessionText.join(s.title, SessionText.course(s))
                    + " (" + DateHelper.Formats.dayOfMonth(s.start) + " " + DateHelper.Formats.shortMonth(s.start) + ")";
            new MaterialAlertDialogBuilder(c)
                    .setMessage(c.getString(R.string.delete_session_body, label))
                    .setPositiveButton(R.string.delete_session_confirm, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            new SessionHelper.Sessions().delete(s, new Callback<Void>() {
                                        @Override
                                        public void onSuccess(Void unused) {
                                            listener.onDeleted();
                                        }

                                        @Override
                                        public void onError(String message) {
                                            listener.onError(message);
                                        }
                                    });
                        }
                    })
                    .setNeutralButton(R.string.delete_share_first, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            listener.onShareCsvFirst();
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        }
    }

    // ============================================================
    // SECTION: Refresh (swipe down to refresh)
    // ============================================================

    /**
     * Swipe down to refresh: the normal Android refresh circle at the top of a page. The page gives
     * its own load method; this class only shows and hides the circle.
     */
    // Based on: Android docs "Add the swipe-to-refresh interface" (SwipeRefreshLayout + OnRefreshListener + setRefreshing(false)) - https://developer.android.com/develop/ui/views/touch-and-input/swipe/add-swipe-interface
    // Idea: Android sample SwipeRefreshLayoutBasic (idea only, no code copied) - https://github.com/android/views-widgets-samples/tree/main/SwipeRefreshLayoutBasic
    public static final class Refresh {

        /** Stop the circle after 10 seconds if Firebase does not answer. */
        public static final long TIMEOUT_MS = 10_000;

        private Refresh() {
        }

        /**
         * Sets up one page: the circle uses the app's main colour, and swiping down calls
         * {@code reload} (the page's normal load method).
         */
        public static void setUp(SwipeRefreshLayout swipe, Runnable reload) {
            swipe.setColorSchemeColors(ContextCompat.getColor(swipe.getContext(), R.color.gold));
            // STEP 1: if Firebase does not answer in 10 s, stop the circle and show a message
            Runnable timeout = new Runnable() {
                @Override
                public void run() {
                    if (swipe.isRefreshing()) {
                        swipe.setRefreshing(false);
                        Snackbar.make(swipe, R.string.error_network, Snackbar.LENGTH_LONG).show();
                    }
                }
            };
            swipe.setTag(R.id.refresh_timeout, timeout);
            // STEP 2: the user let go: load the page again
            swipe.setOnRefreshListener(new SwipeRefreshLayout.OnRefreshListener() {
                @Override
                public void onRefresh() {
                    swipe.removeCallbacks(timeout);
                    swipe.postDelayed(timeout, TIMEOUT_MS);
                    reload.run();
                }
            });
        }

        /** Hides the circle. Call it when the data has loaded or failed. */
        public static void done(@Nullable SwipeRefreshLayout swipe) {
            if (swipe == null || !swipe.isRefreshing()) return;
            Object timeout = swipe.getTag(R.id.refresh_timeout);
            if (timeout instanceof Runnable) {
                swipe.removeCallbacks((Runnable) timeout);
            }
            swipe.setRefreshing(false);
        }
    }
}
