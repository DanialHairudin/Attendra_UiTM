package com.attendra.uitm.activities;

import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.databinding.StudentMainPageBinding;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.helpers.SettingsHelper;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;

import java.util.HashSet;
import java.util.Set;

/** Student area. */
public class StudentMainActivity extends MainTabsActivity {

    private BottomNavigationView nav;
    private final SessionHelper.Subscriptions subs = new SessionHelper.Subscriptions();
    /** Last unread count from the database, kept so the switch can redraw the badge. */
    private int unread;
    @Nullable
    private DataSnapshot notifications;
    private Set<String> hidden = new HashSet<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireSignedIn()) return;
        StudentMainPageBinding binding = StudentMainPageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setUpTabs(binding.mainContainer, binding.bottomNav, savedInstanceState);
        nav = binding.bottomNav;
    }

    @Override
    protected void onStart() {
        super.onStart();
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null || nav == null) return;
        subs.listen(FirebaseHelper.Db.root().child("notifications").child(uid), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                notifications = snapshot;
                countUnread();
            }

            @Override
            public void onError(String message) {
                notifications = null;
                countUnread(); // The tab itself shows the error
            }
        });
        // Notifications of hidden sessions are not listed, so they are not counted either.
        subs.listen(SessionHelper.HiddenSessions.ref(uid), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                hidden = SessionHelper.HiddenSessions.ids(snapshot);
                countUnread();
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    /** Counts the unread notifications for the badge. */
    private void countUnread() {
        int count = 0;
        if (notifications != null) {
            for (DataSnapshot n : notifications.getChildren()) {
                // A future week is not shown yet, so it is not counted.
                Long showAt = n.child("showAt").getValue(Long.class);
                if (showAt != null && showAt > System.currentTimeMillis()) continue;
                boolean alert = "alert".equals(n.child("type").getValue(String.class));
                if (!alert && hidden.contains(n.child("sessionId").getValue(String.class))) continue;
                if (!Boolean.TRUE.equals(n.child("read").getValue(Boolean.class))) {
                    count++;
                }
            }
        }
        unread = count;
        refreshBadge();
    }

    @Override
    protected void onStop() {
        super.onStop();
        subs.clear();
    }

    /** Shows or hides the badge; also called by Settings when the switch changes. */
    public void refreshBadge() {
        if (nav == null) return;
        if (unread == 0 || !SettingsHelper.NotificationPrefs.isOn(this)) {
            nav.removeBadge(R.id.nav_notifications);
            return;
        }
        BadgeDrawable badge = nav.getOrCreateBadge(R.id.nav_notifications);
        badge.setBackgroundColor(ContextCompat.getColor(this, R.color.gold));
        badge.setBadgeTextColor(ContextCompat.getColor(this, R.color.onGold));
        badge.setNumber(unread);
        badge.setContentDescriptionQuantityStringsResource(R.plurals.notifications_badge);
    }

    @Override
    public String role() {
        return Registration.ROLE_STUDENT;
    }

    @Override
    protected Fragment createTab(int itemId) {
        if (itemId == R.id.nav_attendance) return new MyAttendanceFragment();
        if (itemId == R.id.nav_notifications) return new NotificationsFragment();
        if (itemId == R.id.nav_settings) return SettingsFragment.newInstance(role());
        return new StudentHomeFragment();
    }
}
