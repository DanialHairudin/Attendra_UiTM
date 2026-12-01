package com.attendra.uitm.helpers;

import android.util.Patterns;
import androidx.annotation.Nullable;
import com.attendra.uitm.R;
import com.attendra.uitm.model.Registration;
import com.google.firebase.database.DataSnapshot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import static com.attendra.uitm.AttendraApp.str;

/**
 * Names and text: greetings and avatars (Names), short-name suggestions (NameSuggestions), form checks (Validators), the CSV export (Csv) and class group IDs (GroupIds).
 */
public final class TextHelper {

    private TextHelper() {
    }

    // ============================================================
    // SECTION: Names (was util/Names.java)
    // ============================================================

    /** Names for greetings and avatars. */
    public static final class Names {

        /** Titles a lecturer can choose. */
        public static final List<String> LECTURER_TITLES = Collections.unmodifiableList(
                Arrays.asList("Dr.", "Prof. Madya", "Prof.", "Encik", "Puan", "Cik", ""));

        /** Titles that can appear before a full name (lower case, without dots). */
        private static final Set<String> TITLES = new HashSet<>(Arrays.asList(
                "dr", "prof", "madya", "assoc", "professor", "ts", "ir", "encik", "en",
                "puan", "pn", "cik", "mr", "mrs", "ms", "miss", "sir", "dato", "datuk",
                "datin", "haji", "hajah", "hj", "hjh"));
        /** Joining words that are not part of the initials. */
        private static final Set<String> JOINERS = new HashSet<>(Arrays.asList(
                "bin", "binti", "bt", "bte", "b", "b.", "a/l", "a/p", "s/o", "d/o", "@"));

        private Names() {
        }

        /** The name to greet someone with: "{title} {preferredName}", e.g. "Dr. Aina". */
        public static String greetingName(String fullName, String preferredName, String title) {
            String name;
            if (preferredName == null || preferredName.trim().isEmpty()) {
                name = NameSuggestions.first(fullName);
            } else {
                name = preferredName.trim();
            }
            if (title == null || title.trim().isEmpty()) {
                return name;
            }
            return title.trim() + " " + name;
        }

        /** greetingName() read straight from a lecturers/{uid} or students/{uid} snapshot. */
        public static String greetingName(DataSnapshot profile) {
            return greetingName(profile.child("name").getValue(String.class),
                    profile.child("preferredName").getValue(String.class),
                    profile.child("title").getValue(String.class));
        }

        /** Up to two capital letters from the real name words, e.g. "NA". */
        public static String initials(String fullName) {
            List<String> real = new ArrayList<>();
            for (String w : words(fullName)) {
                if (!isTitle(w) && !JOINERS.contains(w.toLowerCase(Locale.ROOT))) {
                    real.add(w);
                }
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < real.size() && sb.length() < 2; i++) {
                sb.append(Character.toUpperCase(real.get(i).charAt(0)));
            }
            if (sb.length() == 0) {
                return "?";
            }
            return sb.toString();
        }

        /** Splits a name into words. */
        private static String[] words(String s) {
            if (s == null || s.trim().isEmpty()) return new String[0];
            return s.trim().split("\\s+");
        }

        /** True if the word is a title such as Dr. */
        private static boolean isTitle(String word) {
            return TITLES.contains(word.toLowerCase(Locale.ROOT).replace(".", ""));
        }
    }

    // ============================================================
    // SECTION: NameSuggestions (was util/NameSuggestions.java)
    // ============================================================

    /** Suggests short names to call someone by, from their full registered name. */
    public static final class NameSuggestions {

        private static final Set<String> SEPARATORS = new HashSet<>(Arrays.asList(
                "bin", "binti", "bt", "bte", "b.", "a/l", "a/p", "s/o", "d/o", "@"));

        private static final Set<String> PREFIXES = new HashSet<>(Arrays.asList(
                "muhammad", "mohammad", "mohamad", "mohamed", "mohd", "muhd", "md", "nur",
                "nurul", "siti", "wan", "nik", "che", "tengku", "syed", "sharifah", "abang",
                "dayang"));

        /** Titles some people type into their full name; they are not part of the name. */
        private static final Set<String> TITLES = new HashSet<>(Arrays.asList(
                "dr", "prof", "madya", "assoc", "professor", "ts", "ir", "encik", "en", "puan",
                "pn", "cik", "mr", "mrs", "ms", "miss", "dato", "datuk", "datin", "tan sri",
                "haji", "hajah", "hj", "hjh"));

        private NameSuggestions() {
        }

        /** The suggestions, best first. */
        public static List<String> suggest(String fullName) {
            List<String> words = words(fullName);
            while (words.size() > 1 && isTitle(words.get(0))) {
                words.remove(0);
            }
            if (words.isEmpty()) return new ArrayList<>();

            // 3. Given name: the words before the first separator.
            List<String> given = new ArrayList<>();
            boolean hasSeparator = false;
            for (String w : words) {
                if (SEPARATORS.contains(w.toLowerCase(Locale.ROOT))) {
                    hasSeparator = true;
                    break;
                }
                given.add(w);
            }
            if (given.isEmpty()) {
                given = words; // Name started with a separator: use everything
            }

            Set<String> out = new LinkedHashSet<>();
            boolean startsWithPrefix = isPrefix(given.get(0));
            if (hasSeparator || startsWithPrefix || given.size() == 1) {
                // 4a. Malay-style: skip leading prefixes for the single-word suggestion.
                int first = 0;
                while (first < given.size() - 1 && isPrefix(given.get(first))) {
                    first++;
                }
                out.add(given.get(first));
                out.add(join(given, 0, given.size()));
                out.add(given.get(0));
            } else {
                // 4b. No separator and no prefix: surname-first names.
                out.add(join(given, 1, given.size()));
                out.add(given.get(given.size() - 1));
                out.add(join(given, 0, given.size()));
                if (given.size() == 2) {
                    out.add(given.get(0)); // e.g. "Kavitha Ramasamy"
                }
            }
            return new ArrayList<>(out);
        }

        /** The first suggestion, used when no preferred name has been chosen yet. */
        public static String first(String fullName) {
            List<String> s = suggest(fullName);
            if (s.isEmpty()) {
                return "";
            }
            return s.get(0);
        }

        /** "2–20 letters and spaces" for the "Other" field. */
        public static String validOther(String typed) {
            if (typed == null) return null;
            String name = typed.trim().replaceAll("\\s+", " ");
            if (name.length() < 2 || name.length() > 20) return null;
            if (!name.matches("[\\p{L} ]+")) return null;
            return name;
        }

        // ----------------------------------------------------------------- helpers

        /** Splits a name into words. */
        private static List<String> words(String s) {
            List<String> list = new ArrayList<>();
            if (s == null) return list;
            for (String w : s.trim().split("\\s+")) {
                if (!w.isEmpty()) {
                    list.add(tidyCase(w));
                }
            }
            return list;
        }

        /** "DANIAL" or "danial" → "Danial". */
        private static String tidyCase(String w) {
            boolean allUpper = w.equals(w.toUpperCase(Locale.ROOT));
            boolean allLower = w.equals(w.toLowerCase(Locale.ROOT));
            if (!allUpper && !allLower) return w;
            if (SEPARATORS.contains(w.toLowerCase(Locale.ROOT))) return w; // Keep "A/P", "bin" as is
            String lower = w.toLowerCase(Locale.ROOT);
            return lower.substring(0, 1).toUpperCase(Locale.ROOT) + lower.substring(1);
        }

        /** True if the word is a prefix such as Muhammad. */
        private static boolean isPrefix(String w) {
            return PREFIXES.contains(w.toLowerCase(Locale.ROOT));
        }

        /** True if the word is a title such as Dr. */
        private static boolean isTitle(String w) {
            return TITLES.contains(w.toLowerCase(Locale.ROOT).replace(".", ""));
        }

        /** Joins the words with spaces. */
        private static String join(List<String> words, int from, int to) {
            return String.join(" ", words.subList(from, to));
        }
    }

    // ============================================================
    // SECTION: Validators (was util/Validators.java)
    // ============================================================

    /** Form checks for the Auth screens. */
    public static final class Validators {

        public static final int MIN_PASSWORD = 8;
        public static final String STUDENT_DOMAIN = "@student.uitm.edu.my";
        public static final String STAFF_DOMAIN = "@uitm.edu.my";

        private Validators() {
        }

        /** Checks the full name. */
        @Nullable
        public static String name(String s) {
            if (s.isEmpty()) return str(R.string.error_name_required);
            if (s.length() < 3) return str(R.string.error_name_short);
            return null;
        }

        /** Basic email check, used on Login and Forgot password. */
        @Nullable
        public static String email(String s) {
            if (s.isEmpty()) return str(R.string.error_email_required);
            if (!Patterns.EMAIL_ADDRESS.matcher(s).matches()) return str(R.string.error_email_invalid);
            return null;
        }

        /** Email check on Register (always on in every build). */
        @Nullable
        public static String registerEmail(String s, String role) {
            String basic = email(s);
            if (basic != null) return basic;
            String lower = s.toLowerCase(Locale.ROOT);
            if (Registration.ROLE_STUDENT.equals(role)) {
                if (!lower.endsWith(STUDENT_DOMAIN)) return str(R.string.error_email_student_domain);
            } else {
                if (!lower.endsWith(STAFF_DOMAIN) || lower.endsWith(STUDENT_DOMAIN)) {
                    return str(R.string.error_email_staff_domain);
                }
            }
            return null;
        }

        /** Turns what the user typed after "+60" into digits only. */
        public static String phoneDigits(String s) {
            String digits = s.replaceAll("[^0-9]", "");
            if (digits.startsWith("0")) {
                digits = digits.substring(1);
            }
            return digits;
        }

        /** Malaysian mobile numbers are 9 or 10 digits after +60. */
        @Nullable
        public static String phone(String s) {
            String digits = phoneDigits(s);
            if (digits.isEmpty()) return str(R.string.error_phone_required);
            if (digits.length() < 9 || digits.length() > 10) return str(R.string.error_phone_invalid);
            return null;
        }

        /** Login: the password only has to be filled in. */
        @Nullable
        public static String loginPassword(String s) {
            if (s.isEmpty()) return str(R.string.error_password_required);
            return null;
        }

        /** Register: a new password needs at least MIN_PASSWORD characters. */
        @Nullable
        public static String password(String s) {
            if (s.isEmpty()) return str(R.string.error_password_required);
            if (s.length() < MIN_PASSWORD) return str(R.string.error_password_short);
            return null;
        }

        /** Checks that both passwords are the same. */
        @Nullable
        public static String confirmPassword(String password, String confirm) {
            if (confirm.isEmpty()) return str(R.string.error_confirm_required);
            if (!confirm.equals(password)) return str(R.string.error_password_mismatch);
            return null;
        }

        /** UiTM student IDs are 10 digits, e.g. 2025125181. */
        @Nullable
        public static String studentId(String s) {
            if (s.isEmpty()) return str(R.string.error_student_id_required);
            if (!s.matches("\\d{10}")) return str(R.string.error_student_id_invalid);
            return null;
        }

        /** Checks the staff ID. */
        @Nullable
        public static String staffId(String s) {
            if (s.isEmpty()) return str(R.string.error_staff_id_required);
            if (!s.matches("[A-Za-z0-9]{3,20}")) return str(R.string.error_staff_id_invalid);
            return null;
        }
    }

    // ============================================================
    // SECTION: Csv (was util/Csv.java)
    // ============================================================

    /** Builds a CSV file (RFC 4180) for the Session Report export. */
    public static final class Csv {

        private static final String BOM = "\uFEFF";

        private final StringBuilder out = new StringBuilder(BOM);

        /** Adds one line. */
        public Csv row(String... fields) {
            for (int i = 0; i < fields.length; i++) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(escape(fields[i]));
            }
            out.append("\r\n");
            return this;
        }

        @Override
        public String toString() {
            return out.toString();
        }

        /** Puts quotes around a value that needs them. */
        public static String escape(String field) {
            if (field == null) return "";
            boolean quote = field.contains(",") || field.contains("\"")
                    || field.contains("\n") || field.contains("\r");
            if (quote) {
                return "\"" + field.replace("\"", "\"\"") + "\"";
            }
            return field;
        }

        /** A safe file name: letters, digits, dash and underscore only. */
        public static String fileName(String base) {
            String clean = base.replaceAll("[^A-Za-z0-9_-]+", "_").replaceAll("_+", "_");
            clean = clean.replaceAll("^_|_$", "");
            if (clean.isEmpty()) {
                clean = "attendance";
            }
            return clean + ".csv";
        }
    }

    // ============================================================
    // SECTION: GroupIds (was util/GroupIds.java)
    // ============================================================

    /**
     * Class group IDs in the official UiTM format: "CD" + programme + part + letter, e.g. programme
     * CS240, part 5, group A → "CDCS2405A".
     */
    public static final class GroupIds {

        private GroupIds() {
        }

        /** "CS240", 5, "A" → "CDCS2405A". */
        public static String build(String programme, int part, String letter) {
            return "CD" + programme + part + letter.toUpperCase(Locale.ROOT);
        }

        /** True for an ID in the old format, e.g. "CS2405A" (but not "CDCS2405A"). */
        public static boolean isOldFormat(String id) {
            return id != null && id.matches("CS\\d{4}[A-Z]");
        }

        /** "CS2405A" → "CDCS2405A". */
        public static String toCdcs(String id) {
            if (isOldFormat(id)) {
                return "CD" + id;
            }
            return id;
        }
    }
}
