# Teacher Desk (native Android – Jetpack Compose, Material 3)

Native rewrite of the Teacher Desk HTML app. Package id is unchanged: `android.suhareb.teacher.desk`.

## Build
**GitHub Actions (no Android Studio needed):** push this folder to a GitHub repo. The *Build APK* workflow
(`.github/workflows/build-apk.yml`) runs automatically. When it finishes, open the run and download the
`TeacherDesk-debug-apk` artifact.

**Android Studio:** open the folder, let Gradle sync, press Run. (The Gradle wrapper jar is not included;
Android Studio creates it, or run `gradle wrapper` once.)

## Moving your old data across (do this BEFORE installing)
1. Old app → Profile → *Download JSON* (workspace data).
2. Old app → Exam Archive → *Download Exam Backup (.zip)* (original Word files).
3. Install this app. If Android refuses because the signing key differs, uninstall the old app first (after steps 1–2).
4. New app → Profile → *Import Data (.json)*, then Exam Archive → *Restore Exam Backup (.zip)*.
The file formats are identical in both directions.

## Test checklist
- [ ] Splash shows 4 s, then dashboard. Tutorial appears on first launch only.
- [ ] Profile: edit name/schools/subjects/classes/types → Save → dashboard shows them.
- [ ] Roster: quick add, advanced add, search, class filter, delete, tap a name → student detail.
- [ ] Roster: export roster .docx opens in Word.
- [ ] Promotion: promote a class with one student excluded → appears in Not Promoted with history.
- [ ] Attendance: change date, set Absent/Late, Mark All Present, filters; dashboard % updates.
- [ ] Grades: create assessment, type marks (live grade), Save Marks, blank = Missed → "Enter score".
- [ ] Grades: chart shows, tap a point; archive filters, Open marks, Delete.
- [ ] Export results .docx and Bulk Export .docx open in Word.
- [ ] Exams: upload .docx, preview, download, delete; backup zip, share, restore.
- [ ] Planner: create lesson, bulk add, filters, delete.
- [ ] Profile: JSON download/share/import; Clear App Data (10 s wait, per-category).
- [ ] Dark mode toggle persists. Rotate the phone: data is kept.

See `ANALYSIS_AND_PLAN.md` for how the original works and what changed.
