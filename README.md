<p align="center">
  <img src="docs/icon.png" width="112" alt="Batch Renamer app icon">
</p>

<h1 align="center">Batch Renamer</h1>

<p align="center">
  <b>Rename many files at once on Android – fully offline.</b><br>
  Numbering · Search & replace · Prefix/suffix · Live preview
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 5.0" src="https://img.shields.io/badge/Version-5.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Batch Renamer renames whole folders of files in one go: number them consecutively, search and replace text, or add a prefix or suffix. A live preview shows every new name and flags conflicts before anything is changed. The file extension is always kept.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 11 or later.

<p align="center">
  <img src="docs/screenshots/en/1_select.png" width="19%" alt="Selecting files and choosing the rename mode">
  <img src="docs/screenshots/en/2_preview.png" width="19%" alt="Live preview of the new names">
  <img src="docs/screenshots/en/3_progress.png" width="19%" alt="Progress with elapsed and remaining time">
  <img src="docs/screenshots/en/4_settings.png" width="19%" alt="Settings with the language list">
  <img src="docs/screenshots/en/5_language.png" width="19%" alt="Language selection on first start">
</p>

## Features

- **Select** individual files, a folder, or a folder including all subfolders – selections are collected and duplicates are detected. Optional file-type filter (e.g. `jpg, png`); sort by name (natural order) or date modified.
- **Rename modes:** number consecutively (optionally restarting in each folder), search & replace (optionally ignoring case), add a prefix or suffix.
- **Live preview** in two collapsible sections – “Will be renamed” and “Stay the same” – with conflict checks for duplicate target names, existing files and invalid characters.
- **Safe swapping:** if old and new names overlap, files are renamed in two steps via temporary names.
- **Progress bar** with percentage, elapsed time and estimated remaining time – in the app and in the notification.
- **Background work:** runs as a foreground service with a notification (including “Cancel”) and continues when you leave the app or switch off the screen, within Android’s 6-hour limit for this kind of task.
- **Buttons** to clear the list, reset a section, reset everything and exit the app.
- **11 languages:** English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian and Urdu. You choose the language on first start and can change it later under menu ⋮ → Settings.
- **Debug log:** one `.txt` file per use (the last 50 are kept) that you can view, save or share via menu ⋮. It is active for 24 hours after installation and afterwards only for a configurable period after each app start (default 1 minute, up to permanent); it can also be switched on manually. Crashes are always recorded.

## Privacy and permissions

- No internet permission, no ads, no tracking, no third-party libraries.
- File access only to the files and folders you pick in the system file picker (Storage Access Framework).
- Notifications and a foreground service are used only to show progress while renaming in the background.
- Debug logs stay on the device unless you share them yourself.

## Build from source

Requirements: JDK 17+ and the Android SDK (platform 36). In the project folder run:

```
./gradlew assembleRelease
```

Without a `keystore.properties` file the release APK is built unsigned. To sign it, place your keystore next to a `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

## Project structure

| File | Purpose |
|---|---|
| `MainActivity.java` | UI, selection, preview, progress and timing, menu, reset/exit |
| `SettingsActivity.java` | Settings: language, debug-log period |
| `LanguageActivity.java` | Language selection on first start |
| `RenameService.java` | Foreground service that does the renaming |
| `Planner.java, RenameRules.java` | Naming logic, sorting, conflict checks (plain Java) |
| `DebugLog.java, LogProvider.java` | Time-controlled debug log, sharing of log files |
| `LocaleHelper.java` | UI language |
| `tools/i18n/` | Translation tables and the generator for res/values*/strings.xml |

## License

Apache License 2.0 – see [LICENSE](LICENSE).
