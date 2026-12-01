package com.attendra.uitm.activities;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.ClassHelper;
import com.attendra.uitm.databinding.LecturerMainPageBinding;
import com.attendra.uitm.model.Registration;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;

/** Lecturer area. */
public class LecturerMainActivity extends MainTabsActivity {

    private static final String EXTRA_CLASSES_TAB = "classes_tab";

    /** Brings the lecturer area back to the front on the Classes tab (from Profile). */
    public static void openClassesTab(Context from) {
        from.startActivity(new Intent(from, LecturerMainActivity.class)
                .putExtra(EXTRA_CLASSES_TAB, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    /** True while the Create session guard is reading, so a double tap opens one wizard. */
    private boolean checkingCreate;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!requireSignedIn()) return;
        LecturerMainPageBinding binding = LecturerMainPageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setUpTabs(binding.mainContainer, binding.bottomNav, savedInstanceState);
        binding.btnFab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCreateSession();
            }
        });
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(EXTRA_CLASSES_TAB, false)) {
            selectTab(R.id.nav_classes);
        }
    }

    @Override
    public String role() {
        return Registration.ROLE_LECTURER;
    }

    @Override
    protected Fragment createTab(int itemId) {
        if (itemId == R.id.nav_classes) return new ClassesFragment();
        if (itemId == R.id.nav_history) return new HistoryFragment();
        if (itemId == R.id.nav_settings) return SettingsFragment.newInstance(role());
        return new LecturerHomeFragment();
    }

    /** Opens the Create Session wizard. */
    public void openCreateSession() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null || checkingCreate) return;
        checkingCreate = true;
        ClassHelper.Teaching.hasCurrent(uid, new Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean hasClasses) {
                if (hasClasses) {
                    startWizard();
                } else {
                    checkClubs(uid);
                }
            }

            @Override
            public void onError(String message) {
                startWizard();
            }
        });
    }

    /** Opens Create Session if the lecturer has a class or a club. */
    private void checkClubs(String uid) {
        String role = Registration.ROLE_LECTURER;
        FirebaseHelper.Db.readOnce(FirebaseHelper.User.clubsQuery(uid, role), new Callback<DataSnapshot>() {
            @Override
            public void onSuccess(DataSnapshot snapshot) {
                if (!FirebaseHelper.User.clubIds(snapshot, uid, role).isEmpty()) {
                    startWizard();
                    return;
                }
                checkingCreate = false;
                if (isFinishing()) return;
                new MaterialAlertDialogBuilder(LecturerMainActivity.this)
                        .setTitle(R.string.teach_needed)
                        .setMessage(R.string.teach_needed_body)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.teach_add_button, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                AddTeachingClassActivity.open(LecturerMainActivity.this);
                            }
                        })
                        .show();
            }

            @Override
            public void onError(String message) {
                startWizard();
            }
        });
    }

    /** Opens the Create Session pages. */
    private void startWizard() {
        checkingCreate = false;
        if (!isFinishing()) {
            CreateSessionActivity.open(this);
        }
    }
}
