<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von Batch Renamer">
</p>

<h1 align="center">Batch Renamer</h1>

<p align="center">
  <b>Viele Dateien auf einmal umbenennen – auf Android, vollständig offline.</b><br>
  Nummerieren · Suchen & Ersetzen · Präfix/Suffix · Live-Vorschau
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 5.0" src="https://img.shields.io/badge/Version-5.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Batch Renamer benennt ganze Ordner auf einmal um: fortlaufend nummerieren, Text suchen und ersetzen oder ein Präfix bzw. Suffix anfügen. Eine Live-Vorschau zeigt jeden neuen Namen und meldet Konflikte, bevor etwas geändert wird. Die Dateiendung bleibt immer erhalten.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 11 oder neuer.

<p align="center">
  <img src="docs/screenshots/de/1_select.png" width="19%" alt="Dateien auswählen und Umbenennungsart wählen">
  <img src="docs/screenshots/de/2_preview.png" width="19%" alt="Live-Vorschau der neuen Namen">
  <img src="docs/screenshots/de/3_progress.png" width="19%" alt="Fortschritt mit vergangener Zeit und Restzeit">
  <img src="docs/screenshots/de/4_settings.png" width="19%" alt="Einstellungen mit der Sprachliste">
  <img src="docs/screenshots/de/5_language.png" width="19%" alt="Sprachwahl beim ersten Start">
</p>

## Funktionen

- **Auswahl** einzelner Dateien, eines Ordners oder eines Ordners samt allen Unterordnern – mehrere Auswahlen werden gesammelt, Doppelte erkannt. Optionaler Dateityp-Filter (z. B. `jpg, png`); Sortierung nach Name (natürliche Reihenfolge) oder Änderungsdatum.
- **Umbenennungsarten:** fortlaufend nummerieren (wahlweise in jedem Ordner neu beginnend), suchen & ersetzen (wahlweise ohne Groß-/Kleinschreibung), Präfix oder Suffix anfügen.
- **Live-Vorschau** in zwei ausklappbaren Bereichen – „Werden umbenannt“ und „Bleiben gleich“ – mit Konfliktprüfung: doppelte Zielnamen, bereits vorhandene Dateien, unzulässige Zeichen.
- **Sicheres Tauschen:** Überschneiden sich alte und neue Namen, wird zweistufig über Zwischennamen umbenannt.
- **Fortschrittsleiste** mit Prozent, vergangener Zeit und geschätzter Restzeit – in der App und in der Benachrichtigung.
- **Hintergrundarbeit:** Vordergrund-Dienst mit Benachrichtigung (inkl. „Abbrechen“), der weiterläuft, wenn die App verlassen oder der Bildschirm ausgeschaltet wird – innerhalb der 6-Stunden-Grenze, die Android für solche Aufgaben setzt.
- **Knöpfe** zum Leeren der Liste, Zurücksetzen eines Bereichs, Zurücksetzen von allem und Beenden der App.
- **11 Sprachen:** Englisch, Deutsch, Mandarin-Chinesisch, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch und Urdu. Die Sprache wird beim ersten Start gewählt und lässt sich später unter Menü ⋮ → Einstellungen ändern.
- **Debug-Protokoll:** eine `.txt`-Datei pro Nutzung (die letzten 50 bleiben erhalten), über Menü ⋮ anzeigen, speichern oder teilen. Aktiv in den ersten 24 Stunden nach der Installation, danach nur in einem einstellbaren Zeitraum nach jedem App-Start (Standard 1 Minute, bis dauerhaft); auch manuell einschaltbar. Abstürze werden immer festgehalten.

## Datenschutz und Berechtigungen

- Keine Internet-Berechtigung, keine Werbung, kein Tracking, keine Fremdbibliotheken.
- Zugriff nur auf die Dateien und Ordner, die du in der Dateiauswahl des Systems wählst (Storage Access Framework).
- Benachrichtigungen und Vordergrund-Dienst dienen nur der Fortschrittsanzeige im Hintergrund.
- Debug-Protokolle bleiben auf dem Gerät, außer du teilst sie selbst.

## Aus dem Quellcode bauen

Voraussetzungen: JDK 17+ und Android SDK (Platform 36). Im Projektordner:

```
./gradlew assembleRelease
```

Ohne `keystore.properties` wird die Release-APK unsigniert gebaut. Zum Signieren den eigenen Keystore neben eine `keystore.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` legen.

## Aufbau des Projekts

| Datei | Aufgabe |
|---|---|
| `MainActivity.java` | Oberfläche, Auswahl, Vorschau, Fortschritt und Zeiten, Menü, Zurücksetzen/Beenden |
| `SettingsActivity.java` | Einstellungen: Sprache, Zeitraum des Debug-Protokolls |
| `LanguageActivity.java` | Sprachwahl beim ersten Start |
| `RenameService.java` | Vordergrund-Dienst, der umbenennt |
| `Planner.java, RenameRules.java` | Namenslogik, Sortierung, Konfliktprüfung (reines Java) |
| `DebugLog.java, LogProvider.java` | Zeitgesteuertes Debug-Protokoll, Teilen der Protokolldateien |
| `LocaleHelper.java` | Sprache der Oberfläche |
| `tools/i18n/` | Übersetzungstabellen und Generator für res/values*/strings.xml |

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).
