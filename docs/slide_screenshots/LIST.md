# Slide screenshots - Attendra UiTM

Taken on 30 November 2026 on the Android emulator (1080 x 2400). Smaller 540 x 1200 copies are in `small/`.
Status bar cleaned with Android demo mode.

| File | Screen | Status |
|---|---|---|
| 01_Registration.png | Create an account (Student tab) | Taken (empty form, nothing submitted) |
| 02_Email_Verification.png | 6-digit email code page | Skipped: it only appears after a real sign-up, which sends an email |
| 03_Login.png | Login | Taken |
| 04_Lecturer_Dashboard.png | Lecturer home with a live session | Taken |
| 05_Teaching_Classes.png | Classes (teaching assignments) | Taken |
| 06_Session_Type.png | New session step 1: type | Taken |
| 07_Venue_and_Radius.png | Step 3: building, room, geofence map, radius | Taken |
| 08_Time_Window.png | Step 4: Mon 28 Sep 2026, 10:00 AM - 12:00 PM, late after 15 min | Taken (before Create) |
| 09_Recurring_Weekly.png | Week list, Sept 2026 - Feb 2027: Week 7 moved to Wed 11 Nov "(changed)", Week 13 (21 Dec, mid-sem break) unticked, "14 sessions will be created" | Taken (before Create) |
| 09a_Recurring_Top.png | Top of the same page: "Date of Week 1", Repeat weekly on, 15 weeks | Taken (extra) |
| 09b_Recurring_Review.png | Review page: "14 sessions will be created ... (Week 13 skipped)" | Taken (extra, before Create) |
| 10_Live_Monitor.png | Live monitor: map, 1 present, 1 not yet | Taken |
| 11_Manual_Attendance.png | Mark manually sheet with a reason | Taken (not saved) |
| 12_Report.png | Session report after closing: 50%, rejected attempt, absent student | Taken |
| 13_Semester_Summary.png | Semester summary: 100% and 0% (below 80%) | Taken |
| 14_Notification.png | Student notification "New session" | Taken |
| 15_Check_In.png | Student check-in page with venue map | Taken |
| 16_Present.png | Check-in result: Present, 17 m inside 60 m | Taken |
| 17_Rejected.png | Check-in result: Rejected, 1612 m outside 60 m | Taken |
| 18_My_Attendance.png | Student My Attendance: 100%, 4 of 4 | Taken |
| 19_Attendance_Alert.png | Student notification "Attendance below 80%" | Taken |

## How they were made (for honesty in the report)

- 01, 03, 05, 06, 07 were taken with the normal app and the TEST lecturer account (no data saved).
- 04 and 08-19 were taken with the app connected to the Firebase Local Emulator (a local test database),
  never the live database. The people are made-up test names: Dr. Nurul Aina binti Ahmad (lecturer),
  Muhammad Hakim bin Zulkifli and Siti Aisyah binti Rahman (students). They are not real students.
- The emulator uses a test position for the CS1 building, so the map shows a nearby area, not the exact building.
- 08, 09, 09a, 09b: the emulator phone date was set to 21 September 2026 so Week 1 (28 Sep) could be chosen.
  Nothing was created.
- 04 and 10-19: the screenshots were taken at night, so the emulator phone's time zone was changed so the
  clock shows a morning class time (10:40 AM). The app and the rules worked with the real time.
- 19: the two earlier sessions (16 and 23 Nov) were added to the test database so the student had 3+ closed
  sessions. The 80% alert itself was sent by the app when the lecturer closed the tutorial session.
- 11: the sheet was filled in to show the feature, then closed without saving.
