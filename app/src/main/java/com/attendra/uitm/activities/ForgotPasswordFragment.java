package com.attendra.uitm.activities;

import static com.attendra.uitm.activities.LoginFragment.text;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.FirebaseHelper;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.databinding.ForgotPasswordPageBinding;
import com.attendra.uitm.helpers.TextHelper;
import com.google.android.material.snackbar.Snackbar;

import java.util.Locale;

/** "Reset password": sends a Firebase password reset link with sendPasswordResetEmail. */
public class ForgotPasswordFragment extends Fragment {

    private ForgotPasswordPageBinding binding;
    private final FirebaseHelper.Auth auth = new FirebaseHelper.Auth();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = ForgotPasswordPageBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.appbar.txtAppbarTitle.setText(R.string.forgot_title);
        binding.appbar.btnBack.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    }
                });
        binding.btnSend.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send();
            }
        });
    }

    /** Checks the email, then sends the reset link. */
    private void send() {
        String email = text(binding.inputEmail.getText()).toLowerCase(Locale.ROOT);
        String error = TextHelper.Validators.email(email);
        binding.layoutEmail.setError(error);
        if (error != null) return;

        setSending(true);
        auth.sendPasswordReset(email, new Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                if (binding == null) return;
                setSending(false);
                // Worded carefully: Firebase doesn't tell us whether the account exists.
                binding.txtSent.setText(getString(R.string.forgot_sent, email));
                binding.cardSent.setVisibility(View.VISIBLE);
            }

            @Override
            public void onError(String message) {
                if (binding == null) return;
                setSending(false);
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    /** Turns the button off while sending. */
    private void setSending(boolean sending) {
        binding.btnSend.setEnabled(!sending);
        if (sending) {
            binding.btnSend.setText(R.string.forgot_sending);
        } else {
            binding.btnSend.setText(R.string.forgot_send);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
