# Attendra UiTM - Developer notes

Plain-English notes for explaining the code in the FYP presentation. One part per feature.

---

## Simple coding style (whole app)

The app does the same things as before. Only the way the code is written changed. The database, the
security rules, the layouts, the texts and the screens were not touched.

### What changed

| Before | Now | Why it is easier |
|---|---|---|
| Lambda: `v -> submit()` | `new View.OnClickListener() { public void onClick(View v) { submit(); } }` | You can see which method Android calls |
| Short if: `x ? a : b` | `if (x) { ... } else { ... }` | Reads from top to bottom |
| Method reference: `this::showMenu` | A normal listener that calls `showMenu(v)` | No hidden step |
| `if (x) a(); else b();` without brackets | Always `{ }` (only one-line `if (x) return;` stays) | No mistakes when adding a line |
| Assigning inside a condition, `--left[0] == 0`, `a \|= b` | One step per line | One idea per line |
| `DropdownAdapter<T>` with a label function | `ScreenHelper.DropdownAdapter` with a list of texts (`List<String>`) | No generics |
| Very long methods | Split into small named methods (`watchClubs`, `renderTotals`, ...) | Each part has a name |
| Methods without a comment | One short comment above each method | Explains the method |

### What was kept on purpose

- The database code (now in `helpers/`, one SECTION per old class) and the ViewModel classes. Removing them would change how
  the app runs, for example when the phone is rotated. New features must not add new ones.
- `FirebaseHelper.Db.root()` for every database call. It also chooses the local emulator in test builds, so do not
  call `FirebaseDatabase.getInstance()` directly.
- `Callback<T>`: Firebase answers later, so every read gives its answer through `onSuccess` or
  `onError`.
- Values kept in an array of one, like `final int[] left = {n}`: Java does not let an inner class
  change a normal local variable.

### How the code is organised

Everything is in `app/src/main/java/com/attendra/uitm/`, in three folders:

| Folder | What is inside |
|---|---|
| `activities/` | Every screen: `...Activity` = a full screen (listed in `AndroidManifest.xml`), `...Fragment` = part of a screen (a tab, a login step or a Create Session step), plus the ViewModels that keep a screen's data when the phone rotates |
| `helpers/` | Everything that is not a screen: Firebase reads and writes, maps, dates, texts, saved settings. Each helper holds a few small classes, each one under its own `// SECTION:` comment |
| `model/` | Plain classes that Firebase fills in (`getValue(Session.class)`). Do not rename these classes or their fields: the database and `app/src/main/keepRules/rules.keep` depend on them |

`AttendraApp.java` stays next to the folders (the manifest points to `.AttendraApp`).

The layouts were not renamed, so a screen and its layout have different endings:
`LoginFragment` uses `login_page.xml` (`LoginPageBinding`).

How to call a helper: `HelperName.SectionName.method(...)`, for example
`FirebaseHelper.Db.root()`, `new SessionHelper.Sessions().create(...)`, `TextHelper.Validators.email(...)`.

#### activities/ (screens)

| File | What it does |
|---|---|
| `BaseActivity` | Parent of every Activity: edge-to-edge, system bar padding, the chosen text size |
| `MainTabsActivity` | Parent of the two main areas: a Fragment on top, bottom navigation below |
| `SplashActivity` | First screen (launcher): routes a signed-in user to the right area |
| `AuthActivity` | Holds the four Auth Fragments below |
| `LoginFragment` | Log in with email and password (hold the logo for the tester panel in debug) |
| `RegisterFragment` + `RegisterViewModel` | Register a student or lecturer |
| `VerificationFragment` + `VerificationViewModel` | 6-digit email code (also used to move a student account to a new phone) |
| `ForgotPasswordFragment` | Sends a Firebase password reset email |
| `LecturerMainActivity` | Lecturer area with tabs: Home, Classes, History, Settings |
| `LecturerHomeFragment` | Lecturer Dashboard |
| `ClassesFragment` | Lecturer's teaching classes |
| `HistoryFragment` | Past and upcoming sessions (cancel or move a weekly session) |
| `ClassDetailActivity` | One class: course, group and student roster |
| `AddTeachingClassActivity` + `AddTeachingClassViewModel` | Add a teaching class |
| `CreateSessionActivity` + `CreateSessionViewModel` | Create Session wizard that holds the five steps below |
| `WizardStep`, `BaseStepFragment` | What every wizard step has in common |
| `TypeStepFragment` | Step 1: Class, Test, SULAM or Club |
| `WhoStepFragment` | Step 2: groups or club |
| `WhereStepFragment` | Step 3: venue, map pin and radius |
| `WhenStepFragment` | Step 4: date, times, late after, Repeat weekly |
| `ReviewStepFragment` | Review, then Start session |
| `LiveMonitorActivity` | Live Monitor: live check-ins, map, Mark, +10 min, Radius, Close |
| `SessionReportActivity` | Report of a closed session, Share CSV |
| `SemesterSummaryActivity` | Each student's % in one course and group, "Below 80%" |
| `StudentMainActivity` | Student area with tabs: Home, My Attendance, Notifications, Settings |
| `StudentHomeFragment` | Student Dashboard |
| `MyAttendanceFragment` | The student's attendance history and % |
| `NotificationsFragment` | Student notifications and alerts |
| `PhoneCheckActivity` | One phone per student account |
| `CheckInActivity` | GPS check-in: venue map, status card, Check in button |
| `CheckInResultActivity` | Present, Late or Rejected with the reason |
| `SettingsFragment` | Settings for both roles: theme, text size, clubs, notifications, Log out |
| `ProfileActivity` | Profile page |
| `MyClubsActivity` | Clubs a student joins or a lecturer advises |
| `PreferredNameActivity` | "What should we call you?" |

#### helpers/ (everything that is not a screen)

| File | Sections inside | What it does |
|---|---|---|
| `Callback` | - | `onSuccess` / `onError`: how every Firebase read gives back its answer |
| `FirebaseHelper` | `Db`, `Auth`, `User`, `AuthErrors`, `Verification` | Opens the database (or the local emulator), log in and register, user profiles, error messages, 6-digit codes |
| `EmailHelper` | - | Sends the code email through Gmail SMTP (JavaMail) |
| `SessionHelper` | `Sessions`, `SessionWatcher`, `SessionAttendanceWatcher`, `HiddenSessions`, `Subscriptions` | Creates sessions (one-off and weekly), live session lists for the dashboards, live data for one session, sessions a student hid, the listener list a screen removes when it closes |
| `CheckInHelper` | `CheckIn`, `AttendanceData` | The student's GPS check-in; the lecturer's manual marks, more time, radius, closing, counting and 80% alerts |
| `ClassHelper` | `Teaching`, `Seed`, `SeedCache` | A lecturer's teaching classes; the seed lists (programmes, groups, clubs, courses, venues) and their in-memory copy |
| `MapHelper` | `OsmSetup`, `MapIcons`, `VenuePinMap`, `LiveCheckInMap`, `CheckInPoint`, `PhotonSearch`, `PlaceResult`, `PlaceSuggestionAdapter` | The OpenStreetMap maps and the place search |
| `DateHelper` | `Formats`, `SemesterUtil`, `RecurringWeeks` | Date and time texts, semester labels, the week list of "Repeat weekly" |
| `TextHelper` | `Names`, `NameSuggestions`, `Validators`, `Csv`, `GroupIds` | Greetings and avatars, short-name suggestions, form checks, CSV export, group IDs like CDCS2405A |
| `SettingsHelper` | `ThemePrefs`, `TextSizePrefs`, `NotificationPrefs` | Choices saved on the phone from Settings |
| `ScreenHelper` | `Ui`, `AttendeeText`, `SessionText`, `SwipeToDismiss`, `LocationPermission`, `DropdownAdapter`, `HomeRouter`, `SessionTypes`, `WeekTimePicker`, `DeleteSessionDialog` | Small pieces shared by many screens, and `HomeRouter`, which opens the right home screen |
| `TestAccountsHelper` | `TestWorld`, `TestAccounts` | Keeps the two tester accounts' data away from real users. Release code uses it too, so it must stay in `main` |

#### model/ (unchanged)

`Attempt`, `Attendance`, `AttendanceRecord`, `Building`, `Club`, `Course`, `Group`, `Programme`,
`Registration`, `Session`, `TeachingAssignment`, `Venue`: one class per database record.

### Sections to know: starting a session (`helpers/SessionHelper.java`, section `Sessions`, method `write`)

- SECTION 1: make the session ID (`push()` makes a unique key).
- SECTION 2: put the session and its index nodes in one map.
- SECTION 3: add one notification for each student.
- SECTION 4: save the map with one write, so everything is saved or nothing is saved.

Database nodes used: `sessions`, `sessionsByLecturer`, `sessionsByGroup` or `sessionsByClub`,
`notifications`.

### If you change ...

| If you change ... | Then ... |
|---|---|
| `labels` in a dropdown | Change the list it comes from in the same order, because `list.get(position)` finds the tapped item |
| `RADIUS_DEFAULT` in `CreateSessionViewModel` | New map-pin sessions start with that radius |
| `LATE_CHOICES` in `WhenStepFragment` | Other "Mark as late after" choices are shown |
| `MAX_ACCURACY_M` in `CheckInActivity` | GPS must be more (smaller) or less (bigger) accurate to check in |

### How to test it on the emulator

1. Register page: switch Student / Lecturer, tap Create account with empty fields, open every dropdown.
2. Student: Home, My Attendance, Notifications (long-press, Mark all), Settings, Profile, check in.
3. Lecturer: Home, Classes, Add class, History, Report, Share CSV, Profile, Preferred name.
4. Create a session, then on the Live Monitor: Mark, +10 min, Radius, Close.

---

## File names

### December 2026: three folders (branch `simplify-structure`)

The app does the same things as before. Only the folders, the file names and the class names
changed. The database paths, the rules, the layouts and the texts were not touched, and `model/` is
the same.

| Before | Now |
|---|---|
| `ui/.../...Page.java` that is an Activity | `activities/...Activity.java` (e.g. `ui/student/CheckInPage` -> `activities/CheckInActivity`) |
| `ui/.../...Page.java` that is a Fragment | `activities/...Fragment.java` (e.g. `ui/auth/LoginPage` -> `activities/LoginFragment`) |
| `data/...Java.java` and the other `data/` files | A SECTION inside a helper (e.g. `data/SessionJava` -> `SessionHelper.Sessions`) |
| `map/*` | `helpers/MapHelper` (same class names as sections) |
| `util/*` | `DateHelper`, `TextHelper`, `SettingsHelper`, `ScreenHelper`, `TestAccountsHelper` |
| `ui/common/*` and the small classes in `ui/session`, `ui/lecturer` | `helpers/ScreenHelper` |
| `data/Callback` | `helpers/Callback` |
| `data/MailSender` | `helpers/EmailHelper` |
| Layouts `..._page.xml` | Not renamed |

### Earlier renames

The files were renamed. The code inside did not change, so the app runs the same.

| Before | Now | Example |
|---|---|---|
| `...Repository.java` | `...Java.java` | `VerificationRepository` -> `VerificationJava` |
| `...Activity.java`, `...Fragment.java` | `...Page.java` | `VerifyEmailFragment` -> `VerificationPage` |
| `activity_...xml`, `fragment_...xml` | `..._page.xml` | `fragment_verify.xml` -> `verification_page.xml` |
| `...Binding` | Follows the XML name | `FragmentVerifyBinding` -> `VerificationPageBinding` |

Android only allows small letters and _ in XML file names. The full list is in `Dev_Manual.pdf`.

---

## One phone per student account

Idea: Google Forms "Limit to 1 response", but one student account per phone. Lecturers and the
tester accounts are not checked.

### Files changed

| File | What changed |
|---|---|
| `activities/PhoneCheckActivity.java` + `phone_check_page.xml` | New page between login and the Student Dashboard |
| `helpers/ScreenHelper.java`, section `HomeRouter` | Students go through the phone check first (login, auto-login, after the email code, after the preferred name) |
| `activities/AuthActivity`, `VerificationFragment`, `VerificationViewModel`, `helpers/FirebaseHelper.Verification` | The 6-digit code page can also move the account to a new phone |
| `activities/CheckInActivity`, `helpers/CheckInHelper.CheckIn` | Check-in also saves `deviceHash` |
| `database.rules.json`, `tools/rules_test.sh` | New rules and tests |

### Sections (`PhoneCheckActivity`)

1. Read the phone ID: `ANDROID_ID` changed to a SHA-256 text. The real ID is never saved.
2. Read `students/{uid}`.
3. Read `devices/{deviceHash}` once.
4. Decide: (a) free phone, link it; (b) my phone, open Home; (c) another student's phone, sign out
   and show "Phone already linked"; (d) I have another phone, ask to move with an email code.

### Database

- `devices/{deviceHash}` = `{ uid, linkedAt }`
- `students/{uid}/deviceHash` and `students/{uid}/deviceMovedAt` (only after a move)
- `attendance` and `attempts`: `deviceHash`

### If you change ...

| If you change ... | Then ... |
|---|---|
| Remove the `deviceHash` check in the `attendance` rule | A friend's phone can check in again |
| Delete `devices/{hash}` in the Firebase console | That phone becomes free again (use this if a student loses a phone) |
| `MOVE_WAIT_MS` in `PhoneCheckActivity` (and 604800000 in the rules) | Students wait a different time before moving again |

Remember: `ANDROID_ID` is different for a debug build and a release build, and after a factory reset.
The phone then looks like a new phone. Publish the new rules and the new APK at the same time.

### How to test

1. Log in as student 1: Home opens. Log out.
2. Log in as student 2 on the same emulator: "Phone already linked".
3. In the console delete `devices/{hash}`, then log in as student 2: Home opens.
4. Log in as student 1 on another emulator: "Move it to this phone?", then the email code.

---

## Recurring weeks - how it works and what to change

The LECTURER picks and edits the weeks. There is no university calendar in the database (no
`semesters` node). `helpers/DateHelper.SemesterUtil` only makes labels such as "March–August 2026" for teaching
assignments; recurring weeks do not use it.

### How it works

1. Time step (`WhenStepFragment.setUpRepeat`, `renderRepeat`, `editWeek`): the "Repeat weekly" switch.
   The date field becomes "Date of Week 1"; "Number of weeks" is 1 to 20 (default 14).
2. The week list (`helpers/DateHelper.RecurringWeeks.build`): one row per week, all ticked. Week n = Week 1 date
   + (n - 1) weeks at the same time. Unticking keeps the numbers (Week 8 off, next is Week 9).
3. [Edit] (`helpers/ScreenHelper.WeekTimePicker.show`): date, then opens, then closes for ONE week.
   `DateHelper.RecurringWeeks.edit` saves it and the row shows "(changed)".
4. Review (`ReviewStepFragment.repeatText`): "13 sessions will be created: Week 1, ..., 7, 9, ...
   (Week 8 skipped)".
5. Create (`SessionHelper.Sessions.createSeries` → `writeSeries`): one session per ticked week with
   `seriesId`, its own `weekNo`, start, end and lateAfter; same groups, venue and radius. Everything
   (series, sessions, indexes, notifications) is ONE multi-path `updateChildren`.
6. Notifications: each week's notification has `showAt` = its start, so students see it only when
   that week opens (`NotificationsFragment`, `StudentMainActivity`), not 14 at once.
7. After creating (History > Upcoming, long-press a future week, `HistoryFragment.showCancelMenu`):
   - "Change date/time of this week" → `SessionHelper.Sessions.moveWeek` (session times + notification
     `showAt`/body, one write)
   - "Cancel this week" / "Cancel all future weeks" → `SessionHelper.Sessions.cancelWeeks` (removes the
     weeks and adds one "Cancelled: ..." notification per student, `type: "cancelled"`)
   - Weeks that are open or closed can't be moved or cancelled (`Session.isFutureWeek`, and the
     rules).
8. Counting: `CheckInHelper.AttendanceData.countSessions` and `SemesterSummaryActivity` use only `closed` sessions;
   the student % uses only sessions with a mark. Future and cancelled weeks never count.
9. Closing: past weeks are closed one after another by `CheckInHelper.AttendanceData.closeOverdue` (Home and
   History). `LiveMonitorActivity` hides Mark / Close until a future week has started.

### What to change

| If you change ... | Then ... |
|---|---|
| `DEFAULT_WEEKS` (14) / `MAX_WEEKS` (20) in `DateHelper.RecurringWeeks` | Also `weekNo`, `weekTotal` and `sessionSeries/weeks` in `database.rules.json` |
| `DateHelper.RecurringWeeks.addWeeks` (7 days) | Every two weeks: `7 * 2 * weeks` |
| What a cancelled week tells students | `SessionHelper.Sessions.cancelNotice`, strings `notify_cancelled_*` |

### Rules (tested in `tools/rules_test.sh` on the emulator only)

- `sessions/start` and `lateAfter` can change only for a weekly session that is open and has not
  started, and the new start must be in the future.
- A notification can be updated (only `showAt` and `body`) by the session's lecturer while the
  week is still in the future.
- A `type: "cancelled"` notification can be created only in the same write that removes the week.

---

## Semester summary and 80% alert

Idea: U-Future attendance report, Moodle Attendance "Report" and "warnings".

### Files changed

| File | What changed |
|---|---|
| `activities/SemesterSummaryActivity` + `semester_summary_page.xml` | New page |
| `ClassesFragment`, `SessionReportActivity` | "Semester summary" button |
| `helpers/CheckInHelper.AttendanceData` | `countCourse` (counting) and `alertGroups` ... `writeAlerts` (alerts after closing) |
| `model/Attendance` | `ATTENDANCE_LIMIT`, `MIN_SESSIONS`, `belowLimit`, `percent` |
| `NotificationsFragment`, `MyAttendanceFragment` | Warning icon; red "Below 80%" line |
| `helpers/DateHelper.SemesterUtil` | `semesterOf(time)` |

### Sections

1. Read the students of the group.
2. Read the closed sessions of this course, group and semester.
3. Count present, late and absent. Percent = (present + late) x 100 / all records.
4. Show the list. "Below 80%" filters it; "Share CSV" exports it.

Only saved records are counted, so a student who registered late is not marked absent for old
sessions, the same as My Attendance.

### Database

- `alerts/{uid}/{courseId}` = the percentage of the last alert
- `notifications/{uid}/{key}` with `type` = "alert"

### If you change ...

| If you change ... | Then ... |
|---|---|
| `ATTENDANCE_LIMIT` to 75 | The list, the red line and the alert all use 75% |
| `MIN_SESSIONS` to 1 | One absence in week 1 already sends an alert |
| `attended()` in `SemesterSummaryActivity` to `present`, and `attended` in `writeAlerts` to `c[PRESENT]` | Late counts as absent |
| Remove the `alerts` node | Students get the same alert every time a session closes |

### How to test

Close 3 sessions where a demo student is absent: after the third one the student gets "Attendance
below 80%". Close one more absent session: a new alert. Close one where the student is present: no
new alert. Open Classes > Semester summary and tap "Below 80%".
