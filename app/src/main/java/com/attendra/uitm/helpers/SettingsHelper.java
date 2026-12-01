package com.attendra.uitm.helpers;

import android.content.Context;

/**
 * Choices saved on the phone from the Settings page: the session notifications switch (NotificationPrefs).
 */
public final class SettingsHelper {

    private SettingsHelper() {
    }

    // ============================================================
    // SECTION: NotificationPrefs (was util/NotificationPrefs.java)
    // ============================================================

    /**
     * The "Session notifications" switch in Settings, saved on the phone in the
     * SharedPreferences file "attendra_prefs".
     */
    public static final class NotificationPrefs {

        private static final String PREFS_NAME = "attendra_prefs";
        private static final String KEY_ON = "notifications_on";

        private NotificationPrefs() {
        }

        /** On unless the student turned it off. */
        public static boolean isOn(Context context) {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ON, true);
        }

        /** Remembers the switch. */
        public static void save(Context context, boolean on) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ON, on).apply();
        }
    }
}
