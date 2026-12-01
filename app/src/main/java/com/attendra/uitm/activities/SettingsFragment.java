package com.attendra.uitm.activities;

import com.attendra.uitm.helpers.ScreenHelper;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.databinding.SettingsPageBinding;
import com.attendra.uitm.databinding.ItemSettingRowBinding;
import com.attendra.uitm.databinding.ItemSwitchRowBinding;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.helpers.ScreenHelper;
import com.attendra.uitm.helpers.SettingsHelper;
import com.attendra.uitm.helpers.TextHelper;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;

/**
 * Settings Page for both roles: profile button, My clubs, session notifications (students) and
 * Log out. The app is always light (no dark mode) and uses the phone's own text size.
 */
public class SettingsFragment extends Fragment {

    private static final String ARG_ROLE = "role";

    /** Creates the page for this role. */
    public static SettingsFragment newInstance(String role) {
        Bundle args = new Bundle();
        args.putString(ARG_ROLE, role);
        SettingsFragment f = new SettingsFragment();
        f.setArguments(args);
        return f;
    }

    private SettingsPageBinding binding;
    private final SessionHelper.Subscriptions subs = new SessionHelper.Subscriptions();
    private String role;
    private ItemSettingRowBinding clubsRow;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SettingsPageBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        role = requireArguments().getString(ARG_ROLE);

        binding.cardProfile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ProfileActivity.open(requireContext(), role);
            }
        });

        if (Registration.ROLE_LECTURER.equals(role)) {
            clubsRow = addRow(binding.listSettings, R.string.label_clubs_lecturer);
        } else {
            clubsRow = addRow(binding.listSettings, R.string.label_clubs_student);
        }
        clubsRow.getRoot().setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MyClubsActivity.open(requireContext(), role);
            }
        });

        // Only students receive notifications.
        if (Registration.ROLE_STUDENT.equals(role)) {
            addNotificationsRow();
        }

        binding.btnLogOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FirebaseAuth.getInstance().signOut();
                ScreenHelper.HomeRouter.openSplash(requireActivity());
            }
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String uid = user.getUid();

        subs.listen(FirebaseHelper.User.profileRef(uid, role), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot profile) {
                String name = profile.child("name").getValue(String.class);
                if (binding == null || name == null) return;
                binding.txtName.setText(name);
                binding.txtAvatar.setText(TextHelper.Names.initials(name));
            }

            @Override
            public void onError(String message) {
                showError(message);
            }
        });

        subs.listen(FirebaseHelper.User.clubsQuery(uid, role), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                if (binding == null) return;
                int n = FirebaseHelper.User.clubIds(snapshot, uid, role).size();
                clubsRow.settingSubtitle.setText(
                        getResources().getQuantityString(R.plurals.clubs_count, n, n));
            }

            @Override
            public void onError(String message) {
                showError(message);
            }
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        subs.clear();
    }

    /** "Session notifications" on/off (NotificationPrefs). */
    private void addNotificationsRow() {
        ItemSwitchRowBinding row = ItemSwitchRowBinding.inflate(getLayoutInflater(),
                binding.listSettings, false);
        row.switchTitle.setText(R.string.settings_notifications);
        row.switchSubtitle.setText(R.string.settings_notifications_note);
        row.switchToggle.setContentDescription(getString(R.string.settings_notifications));
        row.switchToggle.setChecked(SettingsHelper.NotificationPrefs.isOn(requireContext()));
        row.switchToggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                SettingsHelper.NotificationPrefs.save(requireContext(), on);
                if (getActivity() instanceof StudentMainActivity) {
                    ((StudentMainActivity) getActivity()).refreshBadge();
                }
            }
        });
        row.getRoot().setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                row.switchToggle.toggle();
            }
        });
        ScreenHelper.Ui.addRow(binding.listSettings, row.getRoot());
    }

    // ----------------------------------------------------------------- helpers

    /** Adds one row to the list. */
    private ItemSettingRowBinding addRow(android.widget.LinearLayout list, @StringRes int title) {
        ItemSettingRowBinding row = ItemSettingRowBinding.inflate(getLayoutInflater(), list, false);
        row.settingTitle.setText(title);
        ScreenHelper.Ui.addRow(list, row.getRoot());
        return row;
    }

    /** Shows an error message. */
    private void showError(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
