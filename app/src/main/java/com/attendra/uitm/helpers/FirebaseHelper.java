package com.attendra.uitm.helpers;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.attendra.uitm.BuildConfig;
import com.attendra.uitm.R;
import com.attendra.uitm.data.MailSender;
import com.attendra.uitm.data.TestWorld;
import com.attendra.uitm.model.Registration;
import com.attendra.uitm.util.NameSuggestions;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static com.attendra.uitm.AttendraApp.str;

/**
 * Everything about Firebase itself: opening the database (Db), logging in (Auth), user profiles (User), error messages (AuthErrors) and the 6-digit email codes (Verification).
 */
public final class FirebaseHelper {

    private FirebaseHelper() {
    }

    // ============================================================
    // SECTION: Db (was data/Db.java)
    // ============================================================

    /** Single place that opens the Realtime Database. */
    public static final class Db {
    
        /** How long a one-time read may take before we report an error. */
        private static final long READ_TIMEOUT_MS = 15_000;
    
        private static final Handler MAIN = new Handler(Looper.getMainLooper());
    
        private Db() {
        }
    
        /** Debug + -PuseEmulators=true only: the one instance pointed at the local emulator. */
        private static FirebaseDatabase emulator;
    
        /** The database (the local emulator in emulator builds). */
        public static synchronized FirebaseDatabase get() {
            if (!BuildConfig.USE_EMULATORS) return FirebaseDatabase.getInstance(BuildConfig.DATABASE_URL);
            // Kept, because getInstance() after useEmulator() would hand back a new live instance.
            if (emulator == null) {
                emulator = FirebaseDatabase.getInstance(BuildConfig.DATABASE_URL);
                emulator.useEmulator(BuildConfig.EMULATOR_HOST, 9000);
            }
            return emulator;
        }
    
        /** The top of the database tree. */
        public static DatabaseReference root() {
            return get().getReference();
        }
    
        /** A value as text, or null if it is missing. */
        @Nullable
        public static String text(DataSnapshot snapshot) {
            Object value = snapshot.getValue();
            if (value == null) {
                return null;
            }
            return String.valueOf(value);
        }
    
        // ============================================================
        // [READ] Read data one time (all READ functions use this)
        // ============================================================
        /** Reads a path once, with a timeout. */
        public static void readOnce(Query query, Callback<DataSnapshot> callback) {
            final boolean[] done = {false};
            final ValueEventListener listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (done[0]) return;
                    done[0] = true;
                    callback.onSuccess(snapshot);
                }
    
                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    if (done[0]) return;
                    done[0] = true;
                    callback.onError(AuthErrors.database(error));
                }
            };
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (done[0]) return;
                    done[0] = true;
                    query.removeEventListener(listener);
                    callback.onError(str(R.string.error_network));
                }
            }, READ_TIMEOUT_MS);
            query.addListenerForSingleValueEvent(listener);
        }
    
        // ============================================================
        // [WRITE] Save / update / delete data (all CREATE, UPDATE, DELETE use this)
        // ============================================================
        /** Multi-path write (updateChildren) with the same timeout as readOnce. */
        // Based on: Firebase docs "Read and Write Data on Android" (updateChildren) - https://firebase.google.com/docs/database/android/read-and-write
        public static void write(Map<String, Object> updates, Callback<Void> callback) {
            final boolean[] done = {false};
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (done[0]) return;
                    done[0] = true;
                    get().purgeOutstandingWrites();
                    callback.onError(str(R.string.error_network));
                }
            }, READ_TIMEOUT_MS);
            root().updateChildren(updates).addOnCompleteListener(new OnCompleteListener<Void>() {
                @Override
                public void onComplete(Task<Void> task) {
                    if (done[0]) return;
                    done[0] = true;
                    if (task.isSuccessful()) {
                        callback.onSuccess(null);
                    } else {
                        Exception e = task.getException();
                        if (e != null) {
                            callback.onError(AuthErrors.message(e));
                        } else {
                            callback.onError(str(R.string.error_generic));
                        }
                    }
                }
            });
        }
    }

    // ============================================================
    // SECTION: Auth (was data/AuthJava.java)
    // ============================================================

    /** Wraps Firebase Authentication (Email/Password only) for the Auth screens. */
    public static class Auth {
    
        private final FirebaseAuth auth = FirebaseAuth.getInstance();
        private final User users = new User();
    
        public Auth() {
            // Password reset emails follow the phone's language.
            auth.useAppLanguage();
        }
    
        /** The signed-in user, or null. */
        @Nullable
        public FirebaseUser currentUser() {
            return auth.getCurrentUser();
        }
    
        // ============================================================
        // [LOGOUT] Sign the user out
        // ============================================================
        public void signOut() {
            auth.signOut();
        }
    
        // ============================================================
        // [CREATE] Sign up: make the account, then save the profile
        // ============================================================
        /** Register flow. */
        // Based on: Firebase docs "Password-Based Accounts on Android" (createUserWithEmailAndPassword) - https://firebase.google.com/docs/auth/android/password-auth
        public void register(Registration r, Callback<Void> callback) {
            auth.createUserWithEmailAndPassword(r.email, r.password)
                    .addOnSuccessListener(new OnSuccessListener<AuthResult>() {
                        @Override
                        public void onSuccess(AuthResult result) {
                            FirebaseUser user = result.getUser();
                            if (user == null) {
                                callback.onError(str(R.string.error_create_account));
                                return;
                            }
                            users.createProfile(user.getUid(), r, new Callback<Void>() {
                                @Override
                                public void onSuccess(Void unused) {
                                    callback.onSuccess(null);
                                }
    
                                @Override
                                public void onError(String message) {
                                    if (!r.isStudent()) {
                                        undoSignUp(user, str(R.string.error_save_profile, message), callback);
                                        return;
                                    }
                                    // A taken student ID is the likely cause; say so plainly.
                                    users.isStudentIdTaken(r.studentId, user.getUid(), new Callback<Boolean>() {
                                        @Override
                                        public void onSuccess(Boolean taken) {
                                            if (taken) {
                                                undoSignUp(user, str(R.string.error_student_id_taken),
                                                        callback);
                                            } else {
                                                undoSignUp(user, str(R.string.error_save_profile,
                                                        message), callback);
                                            }
                                        }
    
                                        @Override
                                        public void onError(String ignored) {
                                            undoSignUp(user, str(R.string.error_save_profile, message), callback);
                                        }
                                    });
                                }
                            });
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(Exception e) {
                            callback.onError(AuthErrors.message(e));
                        }
                    });
        }
    
        // ============================================================
        // [DELETE] Remove a half-made account if saving the profile failed
        // ============================================================
        /** Removes the half-made account so the email can be used again, then reports the error. */
        private void undoSignUp(FirebaseUser user, String error, Callback<Void> callback) {
            user.delete().addOnCompleteListener(new OnCompleteListener<Void>() {
                @Override
                public void onComplete(Task<Void> t) {
                    auth.signOut();
                    callback.onError(error);
                }
            });
        }
    
        /** Where a signed-in user should go next. */
        public static final class Route {
            /** "lecturer" or "student", from roles/{uid}. */
            public final String role;
            /** Email not verified yet → the caller shows the Verify screen. */
            public final boolean unverified;
            /** No preferred name yet → the Preferred Name Page before the dashboard. */
            public final boolean needsName;
    
            Route(String role, boolean unverified, boolean needsName) {
                this.role = role;
                this.unverified = unverified;
                this.needsName = needsName;
            }
        }
    
        // ============================================================
        // [LOGIN] Sign in with email and password
        // ============================================================
        /** Log in, then work out where to go (see resolveHome). */
        // Based on: Firebase docs "Password-Based Accounts on Android" (signInWithEmailAndPassword) - https://firebase.google.com/docs/auth/android/password-auth
        public void login(String email, String password, Callback<Route> callback) {
            auth.signInWithEmailAndPassword(email, password)
                    .addOnSuccessListener(new OnSuccessListener<AuthResult>() {
                        @Override
                        public void onSuccess(AuthResult result) {
                            FirebaseUser user = result.getUser();
                            if (user == null) {
                                callback.onError(str(R.string.error_login_failed));
                            } else {
                                resolveHome(user, callback);
                            }
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(Exception e) {
                            callback.onError(AuthErrors.message(e));
                        }
                    });
        }
    
        // ============================================================
        // [READ] Decide which screen to open after login
        // ============================================================
        /**
         * Works out where a signed-in user should go: Verify screen, Preferred Name Page, or the
         * dashboard for their role.
         */
        public void resolveHome(FirebaseUser user, Callback<Route> callback) {
            loadRole(user, new Callback<String>() {
                @Override
                public void onSuccess(String role) {
                    users.loadAccountState(user.getUid(), role, new Callback<User.AccountState>() {
                        @Override
                        public void onSuccess(User.AccountState s) {
                            TestWorld.remember(user.getUid(), s.isTest);
                            boolean unverified = !s.emailVerified && !s.isTest;
                            boolean needsName = !s.isTest && !s.hasPreferredName;
                            callback.onSuccess(new Route(role, unverified, needsName));
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [READ] Get the role and make sure it is valid
        // ============================================================
        /** Reads the signed-in user's role from roles/{uid}. */
        public void loadRole(FirebaseUser user, Callback<String> callback) {
            users.getRole(user.getUid(), new Callback<String>() {
                @Override
                public void onSuccess(String role) {
                    if (Registration.ROLE_LECTURER.equals(role) || Registration.ROLE_STUDENT.equals(role)) {
                        callback.onSuccess(role);
                    } else {
                        auth.signOut();
                        callback.onError(str(R.string.error_no_profile));
                    }
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [EMAIL] Send the reset password email
        // ============================================================
        /** Sends a password reset link. */
        public void sendPasswordReset(String email, Callback<Void> callback) {
            auth.sendPasswordResetEmail(email)
                    .addOnSuccessListener(new OnSuccessListener<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            callback.onSuccess(null);
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(Exception e) {
                            callback.onError(AuthErrors.message(e));
                        }
                    });
        }
    }

    // ============================================================
    // SECTION: User (was data/UserJava.java)
    // ============================================================

    /** Reads and writes a user's account data. */
    public static class User {
    
        /** "lecturers" or "students": the profile node for a role. */
        public static String profileNode(String role) {
            if (Registration.ROLE_LECTURER.equals(role)) {
                return "lecturers";
            }
            return "students";
        }
    
        /** lecturers/{uid} or students/{uid}, for a live listener. */
        public static DatabaseReference profileRef(String uid, String role) {
            return Db.root().child(profileNode(role)).child(uid);
        }
    
        /** Where a user's clubs are listed. */
        public static Query clubsQuery(String uid, String role) {
            if (Registration.ROLE_LECTURER.equals(role)) {
                return Db.root().child("clubAdvisors");
            }
            return Db.root().child("studentClubs").child(uid);
        }
    
        // ============================================================
        // [UPDATE] Join or leave a club
        // ============================================================
        /**
         * Joins or leaves a club (student), or starts or stops advising it (lecturer), in ONE
         * updateChildren so the indexes stay in sync.
         */
        public void setClub(String uid, String role, String clubId, boolean on,
                            Callback<Void> callback) {
            Object value;
            if (on) {
                value = Boolean.TRUE;
            } else {
                value = null;
            }
            Map<String, Object> updates = new HashMap<>();
            if (Registration.ROLE_LECTURER.equals(role)) {
                updates.put("clubAdvisors/" + clubId + "/" + uid, value);
            } else {
                updates.put("studentClubs/" + uid + "/" + clubId, value);
                updates.put("clubMembers/" + clubId + "/" + uid, value);
            }
            Db.write(updates, callback);
        }
    
        // ============================================================
        // [UPDATE] Save the user's phone number
        // ============================================================
        /** Saves {lecturers|students}/{uid}/phone, e.g. "+60123456789". */
        public void setPhone(String uid, String role, String phone, Callback<Void> callback) {
            Map<String, Object> updates = new HashMap<>();
            updates.put(profileNode(role) + "/" + uid + "/phone", phone);
            Db.write(updates, callback);
        }
    
        /** How long after sign-up a student may change their track (once). Matches the rules. */
        public static final long TRACK_CHANGE_WINDOW_MS = 7L * 24 * 60 * 60 * 1000;
    
        // ============================================================
        // [UPDATE] Save the student's track (elective)
        // ============================================================
        /**
         * Student only: the track they picked, e.g. "BIG_DATA" (when their group doesn't set one).
         * The first pick is free; replacing a track also stamps trackChangedAt, which locks it for good.
         */
        public void setTrack(String uid, String track, boolean isChange, Callback<Void> callback) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("students/" + uid + "/track", track);
            if (isChange) {
                updates.put("students/" + uid + "/trackChangedAt", ServerValue.TIMESTAMP);
            }
            Db.write(updates, callback);
        }
    
        /** Club IDs (sorted) from a clubsQuery() snapshot. */
        public static List<String> clubIds(DataSnapshot snapshot, String uid, String role) {
            List<String> ids = new ArrayList<>();
            for (DataSnapshot club : snapshot.getChildren()) {
                boolean mine;
                if (Registration.ROLE_LECTURER.equals(role)) {
                    mine = Boolean.TRUE.equals(club.child(uid).getValue(Boolean.class));
                } else {
                    mine = Boolean.TRUE.equals(club.getValue(Boolean.class));
                }
                if (mine) {
                    ids.add(club.getKey());
                }
            }
            Collections.sort(ids);
            return ids;
        }
    
        // ============================================================
        // [CREATE] Save a new user's profile into the database
        // ============================================================
        /**
         * Writes the new user's role, profile and every index node in ONE multi-path updateChildren()
         * call.
         */
        public void createProfile(String uid, Registration r, Callback<Void> callback) {
            Map<String, Object> profile = new HashMap<>();
            profile.put("name", r.name);
            profile.put("email", r.email);
            profile.put("phone", r.phone);
            profile.put("emailVerified", false);
            profile.put("createdAt", ServerValue.TIMESTAMP);
    
            Map<String, Object> updates = new HashMap<>();
            if (r.isStudent()) {
                profile.put("studentId", r.studentId);
                profile.put("programme", r.programme);
                profile.put("part", r.part);
                profile.put("groupId", r.groupId);
                if (r.track != null) {
                    profile.put("track", r.track);
                }
                // Claims the student ID; the rules allow each ID to be claimed only once.
                updates.put("studentIds/" + r.studentId, uid);
                updates.put("studentsByGroup/" + r.groupId + "/" + uid, true);
                for (String clubId : r.clubIds) {
                    updates.put("studentClubs/" + uid + "/" + clubId, true);
                    updates.put("clubMembers/" + clubId + "/" + uid, true);
                }
            } else {
                profile.put("staffId", r.staffId);
                for (String clubId : r.clubIds) {
                    updates.put("clubAdvisors/" + clubId + "/" + uid, true);
                }
            }
            updates.put("roles/" + uid, r.role);
            updates.put(profileNode(r.role) + "/" + uid, profile);
    
            Db.write(updates, callback);
        }
    
        // ============================================================
        // [READ] Check if a student ID is already used
        // ============================================================
        /** True if studentIds/{studentId} is already claimed by an account other than {@code uid}. */
        public void isStudentIdTaken(String studentId, String uid, Callback<Boolean> callback) {
            readString("studentIds/" + studentId, new Callback<String>() {
                @Override
                public void onSuccess(String owner) {
                    callback.onSuccess(owner != null && !owner.equals(uid));
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [READ] Get the user's role (student or lecturer)
        // ============================================================
        /** Reads roles/{uid}. */
        public void getRole(String uid, Callback<String> callback) {
            readString("roles/" + uid, callback);
        }
    
        // ============================================================
        // [READ] Get the user's name
        // ============================================================
        /** Reads {lecturers|students}/{uid}/name (used by the placeholder home screens). */
        public void getName(String uid, String role, Callback<String> callback) {
            readString(profileNode(role) + "/" + uid + "/name", callback);
        }
    
        /** What login needs to know about a profile to decide where to go. */
        public static final class AccountState {
            public boolean emailVerified;
            /** Test accounts skip verification and the Preferred Name Page. */
            public boolean isTest;
            public boolean hasPreferredName;
        }
    
        // ============================================================
        // [READ] Get the user's profile after login
        // ============================================================
        /** Reads {lecturers|students}/{uid} once. */
        public void loadAccountState(String uid, String role, Callback<AccountState> callback) {
            Db.readOnce(Db.root().child(profileNode(role)).child(uid),
                    new Callback<DataSnapshot>() {
                        @Override
                        public void onSuccess(DataSnapshot profile) {
                            AccountState state = new AccountState();
                            state.emailVerified = Boolean.TRUE.equals(
                                    profile.child("emailVerified").getValue(Boolean.class));
                            state.isTest = Boolean.TRUE.equals(
                                    profile.child("isTest").getValue(Boolean.class));
                            String preferred = profile.child("preferredName").getValue(String.class);
                            state.hasPreferredName = preferred != null && !preferred.trim().isEmpty();
                            callback.onSuccess(state);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
        }
    
        /** Reads one text value. */
        private void readString(String path, Callback<String> callback) {
            Db.readOnce(Db.root().child(path), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    callback.onSuccess(snapshot.getValue(String.class));
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    }

    // ============================================================
    // SECTION: AuthErrors (was data/AuthErrors.java)
    // ============================================================

    /** Turns Firebase exceptions into short, formal messages for the user. */
    public static final class AuthErrors {
    
        private AuthErrors() {
        }
    
        /** Message for an Authentication (or database write) exception. */
        public static String message(Exception e) {
            if (e instanceof FirebaseNetworkException) {
                return str(R.string.error_network);
            }
            if (e instanceof FirebaseTooManyRequestsException) {
                return str(R.string.error_too_many_requests);
            }
            if (e instanceof FirebaseAuthUserCollisionException) {
                return str(R.string.error_email_in_use);
            }
            if (e instanceof FirebaseAuthWeakPasswordException) {
                return str(R.string.error_password_short);
            }
            if (e instanceof FirebaseAuthInvalidUserException) {
                return str(R.string.error_account_unavailable);
            }
            if (e instanceof FirebaseAuthInvalidCredentialsException) {
                // Firebase gives the same error for a wrong email and a wrong password (email
                // enumeration protection), so we can't say which one it was.
                return str(R.string.error_wrong_credentials);
            }
            if (e instanceof FirebaseAuthException
                    && "ERROR_OPERATION_NOT_ALLOWED".equals(((FirebaseAuthException) e).getErrorCode())) {
                return str(R.string.error_sign_in_disabled);
            }
            // Database write failures arrive as a DatabaseException whose message contains "Permission
            // denied" when the security rules refuse them.
            String msg = e.getMessage();
            if (msg != null && msg.toLowerCase(Locale.ROOT).contains("permission denied")) {
                return str(R.string.error_permission_denied);
            }
            return str(R.string.error_generic);
        }
    
        /** Message for a failed database read. */
        public static String database(DatabaseError error) {
            switch (error.getCode()) {
                case DatabaseError.PERMISSION_DENIED:
                    return str(R.string.error_permission_denied);
                case DatabaseError.DISCONNECTED:
                case DatabaseError.NETWORK_ERROR:
                    return str(R.string.error_network);
                default:
                    return str(R.string.error_generic);
            }
        }
    }

    // ============================================================
    // SECTION: Verification (was data/VerificationJava.java)
    // ============================================================

    /** 6-digit email verification codes. */
    public static class Verification {
    
        public static final int MAX_ATTEMPTS = 5;
        /** Resend is disabled for this long after each send. */
        public static final long RESEND_COOLDOWN_MS = 30_000;
    
        /** Result of checking a typed code. */
        public enum Result { OK, WRONG, TOO_MANY, EXPIRED }
    
        /** The code that is waiting to be entered, as stored in the database. */
        public static class Pending {
            public final long expiresAt;
            public final long sentAt;
            public final int attempts;
    
            Pending(long expiresAt, long sentAt, int attempts) {
                this.expiresAt = expiresAt;
                this.sentAt = sentAt;
                this.attempts = attempts;
            }
        }
    
        /** SecureRandom, not Random: its numbers can't be predicted from earlier ones. */
        private static final SecureRandom RANDOM = new SecureRandom();
    
        private final MailSender mail;
    
        public Verification(Context context) {
            mail = new MailSender(context);
        }
    
        /** Where the waiting code is saved. */
        private static String codePath(String uid) {
            return "verificationCodes/" + uid;
        }
    
        // ============================================================
        // [CREATE] Make a new 6-digit code and email it
        // ============================================================
        /** Creates a NEW code, saves its hash and emails it. */
        public void sendNewCode(String uid, String role, Callback<Long> callback) {
            Db.readOnce(Db.root().child(User.profileNode(role)).child(uid),
                    new Callback<DataSnapshot>() {
                        @Override
                        public void onSuccess(DataSnapshot profile) {
                            String name = profile.child("name").getValue(String.class);
                            String email = profile.child("email").getValue(String.class);
                            if (email == null) {
                                callback.onError(str(R.string.error_no_profile));
                                return;
                            }
                            // {{NAME}} is the first name suggestion ("Danial"): no preferred name
                            // exists yet at this point.
                            saveAndSend(uid, role, NameSuggestions.first(name), email, callback);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
        }
    
        /** Saves the hash of a new code, then emails the code. */
        private void saveAndSend(String uid, String role, String name, String email,
                                 Callback<Long> callback) {
            String code = newCode();
            long now = System.currentTimeMillis();
            long expiresAt = now + BuildConfig.CODE_TTL_MINUTES * 60_000L;
    
            Map<String, Object> record = new HashMap<>();
            record.put("codeHash", hash(uid, code));
            record.put("expiresAt", expiresAt);
            record.put("sentAt", now);
            record.put("attempts", 0);
            Map<String, Object> updates = new HashMap<>();
            updates.put(codePath(uid), record);
    
            Db.write(updates, new Callback<Void>() {
                @Override
                public void onSuccess(Void unused) {
                    mail.sendVerificationCode(email, name, role, code, new Callback<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            callback.onSuccess(expiresAt);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    // The database could not be reached, so the email can't be sent either.
                    callback.onError(str(R.string.code_send_failed));
                }
            });
        }
    
        // ============================================================
        // [READ] Get the code that is waiting (for the timer)
        // ============================================================
        /** Reads the waiting code (for the countdown). */
        public void loadPending(String uid, Callback<Pending> callback) {
            Db.readOnce(Db.root().child(codePath(uid)), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        callback.onSuccess(toPending(snapshot));
                    } else {
                        callback.onSuccess(null);
                    }
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        // ============================================================
        // [UPDATE] Check the typed code and mark the email as verified
        // ============================================================
        /** Checks a typed code. If it is right, "extra" is saved in the same write. */
        public void verify(String uid, String role, String code, Map<String, Object> extra,
                           Callback<Result> callback) {
            Db.readOnce(Db.root().child(codePath(uid)), new Callback<DataSnapshot>() {
                @Override
                public void onSuccess(DataSnapshot snapshot) {
                    String savedHash = snapshot.child("codeHash").getValue(String.class);
                    Pending pending;
                    if (snapshot.exists()) {
                        pending = toPending(snapshot);
                    } else {
                        pending = null;
                    }
                    if (savedHash == null || pending == null
                            || System.currentTimeMillis() >= pending.expiresAt) {
                        callback.onSuccess(Result.EXPIRED);
                        return;
                    }
                    if (pending.attempts >= MAX_ATTEMPTS) {
                        callback.onSuccess(Result.TOO_MANY);
                        return;
                    }
    
                    Map<String, Object> updates = new HashMap<>();
                    final Result result;
                    if (savedHash.equals(hash(uid, code))) {
                        updates.put(User.profileNode(role) + "/" + uid + "/emailVerified", true);
                        updates.put(codePath(uid), null); // Null deletes the node
                        updates.putAll(extra);
                        result = Result.OK;
                    } else {
                        int attempts = pending.attempts + 1;
                        updates.put(codePath(uid) + "/attempts", attempts);
                        if (attempts >= MAX_ATTEMPTS) {
                            result = Result.TOO_MANY;
                        } else {
                            result = Result.WRONG;
                        }
                    }
                    Db.write(updates, new Callback<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            callback.onSuccess(result);
                        }
    
                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
                }
    
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        }
    
        /** Turns the database values into a Pending. */
        private static Pending toPending(DataSnapshot s) {
            Long expiresAt = s.child("expiresAt").getValue(Long.class);
            Long sentAt = s.child("sentAt").getValue(Long.class);
            Long attempts = s.child("attempts").getValue(Long.class);
            // A missing number counts as 0.
            if (expiresAt == null) {
                expiresAt = 0L;
            }
            if (sentAt == null) {
                sentAt = 0L;
            }
            if (attempts == null) {
                attempts = 0L;
            }
            return new Pending(expiresAt, sentAt, attempts.intValue());
        }
    
        /** Random 000000–999999. Leading zeros are kept, so it is always 6 digits. */
        private static String newCode() {
            return String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        }
    
        /** SHA-256 of "uid:code", written as 64 lowercase hex characters. */
        static String hash(String uid, String code) {
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                byte[] bytes = digest.digest((uid + ":" + code).getBytes(StandardCharsets.UTF_8));
                StringBuilder hex = new StringBuilder(bytes.length * 2);
                for (byte b : bytes) {
                    hex.append(String.format(Locale.ROOT, "%02x", b));
                }
                return hex.toString();
            } catch (NoSuchAlgorithmException e) {
                // Every Android version has SHA-256, so this can't happen.
                throw new IllegalStateException(e);
            }
        }
    }
}
