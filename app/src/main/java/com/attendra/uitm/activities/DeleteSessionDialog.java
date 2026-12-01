package com.attendra.uitm.activities;

import android.content.Context;
import android.content.DialogInterface;

import com.attendra.uitm.R;
import com.attendra.uitm.helpers.Callback;
import com.attendra.uitm.helpers.SessionHelper;
import com.attendra.uitm.model.Session;
import com.attendra.uitm.helpers.DateHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * "Delete Test 1 · ICT600 (13 Oct)?" confirm dialog, shared by the Session Report Page and the
 * Session History tab.
 */
final class DeleteSessionDialog {

    interface Listener {
        /** "Share CSV first": export the report before deciding. */
        void onShareCsvFirst();

        void onDeleted();

        void onError(String message);
    }

    private DeleteSessionDialog() {
    }

    /** Asks, then deletes the session. */
    static void show(Context c, Session s, Listener listener) {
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
