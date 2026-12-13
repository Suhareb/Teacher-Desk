<p align="center">
  <img src="docs/app-icon.png" alt="Teacher Desk app icon" width="120" />
</p>

<h1 align="center">Teacher Desk for Android</h1>

<p align="center">
  A native Android app (Kotlin, Jetpack Compose, Material 3) that helps teachers who work at several schools
  manage students, attendance, grades, lesson plans and exam papers, all stored privately on the phone.
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest APK</b></a>
</p>

---

## Screenshots

| Dashboard | Student roster | Attendance | Grades |
|:--:|:--:|:--:|:--:|
| <img src="docs/screenshots/01-dashboard.png" width="200"/> | <img src="docs/screenshots/02-roster.png" width="200"/> | <img src="docs/screenshots/03-attendance.png" width="200"/> | <img src="docs/screenshots/04-grades.png" width="200"/> |

| Exam archive | Lesson planner | Teacher profile |
|:--:|:--:|:--:|
| <img src="docs/screenshots/05-exam-archive.png" width="200"/> | <img src="docs/screenshots/06-lesson-planner.png" width="200"/> | <img src="docs/screenshots/07-profile.png" width="200"/> |

*Student names in the screenshots are blurred for privacy.*

## Features

- **Dashboard**: student, attendance, assessment and lesson totals, plus top 5 and bottom 5 student rankings with school, class and subject filters.
- **Student roster**: quick add, advanced add, search, class filter, student detail pages, Word roster export, and a **promotion tool** that keeps a history of students who were not promoted.
- **Attendance**: pick a date, mark Present / Absent / Late, mark everyone present, filter by school, class and subject.
- **Grades and performance**: create assessments, enter scores with live grades, missed-assessment handling, performance curve, assessment archive with filters, and a **ranked results table** (best to worst).
- **Word exports**: assessment results, bulk results and class rosters as `.docx`.
- **Exam archive**: store Word exam papers, search and filter them, preview, download, back up to a ZIP and restore.
- **Lesson planner**: lesson plans by subject and class, with bulk topic import.
- **Backup and restore**: whole-workspace JSON backup (download, share, import). Backups made by the old web version of Teacher Desk import directly.
- **In-app updates**: checks this repository's GitHub Releases and installs new versions (see below).
- Light and dark mode, works fully offline.

## Install

1. Open the [latest release](../../releases/latest) on your phone and download `TeacherDesk-x.y.z.apk`.
2. Open the file. If Android asks, allow your browser or file manager to **install unknown apps**.
3. Tap **Install**. Teacher Desk starts blank: open **Profile** first and add your name, schools, subjects, classes and assessment types.

## In-app updates

Open **Profile → App Updates** and tap **Check for updates**. The app also checks quietly in the background (at most every 12 hours) and shows a prompt when a newer release exists.

1. The app finds the newest release on GitHub and compares its tag (for example `v3.2.0`) with the installed version.
2. It downloads the APK attached to that release.
3. It opens Android's installer. **Android always asks you to confirm an update once**; no app can install silently on a normal phone.
4. The first time, Android also asks you to allow Teacher Desk to install apps. Allow it, then tap **Install update** again.

Updates keep all your data. Requirements: the repository must be **public**, and every release must have the APK attached (the release workflow does this for you).

## Publishing a new version (maintainer)

1. Push your changes to `main`.
2. Create a tag and push it, or use **GitHub → Releases → Draft a new release** and create a new tag such as `v3.2.0`:
   ```bash
   git tag v3.2.0
   git push origin v3.2.0
   ```
3. The **Release APK** workflow (`.github/workflows/release.yml`) builds a signed APK and attaches it to the release as `TeacherDesk-3.2.0.apk`. Installed apps will offer it as an update.

The version name comes from the tag, and the version code is calculated from it (`3.2.0` becomes `30200`), so always use a higher tag than the last release.

> **Signing key.** Android only installs an update if it is signed with the same key as the installed app. The project
> signs every build with `app/keystore/teacherdesk-release.jks` so updates always match. The key and its password are
> committed to the repository, which is convenient but means anyone with the repository could sign an app with the same
> identity. If that matters to you, replace it with your own key kept in GitHub Secrets (anyone installing a build signed with
> a different key must uninstall the old version first, so back up your data before switching).

## Moving data from the old HTML app

1. Old app: **Profile → Download JSON** and **Exam Archive → Download Backup (.zip)**.
2. Install this app (uninstall the old one first if Android refuses because the signing key differs).
3. New app: **Profile → Import Data (.json)**, then **Exam Archive → Restore Exam Backup (.zip)**.

## App icon

| What | Where |
|---|---|
| Source image (512 × 512 PNG) | [`docs/app-icon.png`](docs/app-icon.png) |
| Launcher icons used by Android | `app/src/main/res/mipmap-mdpi` … `mipmap-xxxhdpi` → `ic_launcher.png` |
| Splash image (shown for 4 seconds) | `app/src/main/res/drawable-nodpi/splash.jpg` |

To change the icon, open the project in Android Studio and use **right-click `res` → New → Image Asset**, or replace each
`ic_launcher.png` with the same name and size (48, 72, 96, 144 and 192 px).

## Build from source

**GitHub Actions (no Android Studio needed):** every push runs [`build-apk.yml`](.github/workflows/build-apk.yml); open the run and download the
`TeacherDesk-debug-apk` artifact.

**Android Studio:** open the folder, let Gradle sync, then Run. For the in-app updater to know your repository in local
builds, add this line to `gradle.properties`:

```
githubRepo=YOUR-USERNAME/Teacher-Desk
```

Requirements: JDK 17, Android SDK 35. Min SDK is 23 (Android 6.0).

## Project layout

```
app/src/main/java/android/suhareb/teacher/desk/
  data/      models, JSON reading/writing, local storage
  logic/     grading, rankings, filters, helpers
  export/    Word (.docx) export, exam ZIP backup, DOCX preview reader
  update/    GitHub release checker, APK download and install
  ui/        view model, navigation shell, shared components, theme, screens
docs/        screenshots, app icon, analysis of the original HTML app
.github/workflows/   build-apk.yml (every push), release.yml (version tags)
```

## Privacy

All data stays on the device. The app only uses the internet to check GitHub for new releases and to download an update
you approve. There are no accounts, analytics or ads.

## Author

Created by Suhail Salim. All rights reserved.
