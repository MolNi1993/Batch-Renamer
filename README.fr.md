<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l’app Batch Renamer">
</p>

<h1 align="center">Batch Renamer</h1>

<p align="center">
  <b>Renommez de nombreux fichiers d’un coup sur Android – entièrement hors ligne.</b><br>
  Numérotation · Rechercher-remplacer · Préfixe/suffixe · Aperçu en direct
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 5.0" src="https://img.shields.io/badge/Version-5.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Batch Renamer renomme des dossiers entiers en une seule fois : numérotation à la suite, recherche et remplacement de texte, ou ajout d’un préfixe ou d’un suffixe. Un aperçu en direct montre chaque nouveau nom et signale les conflits avant toute modification. L’extension des fichiers est toujours conservée.

**Téléchargement :** l’APK se trouve sur la [page Releases](../../releases/latest). Nécessite Android 11 ou plus récent.

<p align="center">
  <img src="docs/screenshots/fr/1_select.png" width="19%" alt="Sélection des fichiers et choix du mode de renommage">
  <img src="docs/screenshots/fr/2_preview.png" width="19%" alt="Aperçu en direct des nouveaux noms">
  <img src="docs/screenshots/fr/3_progress.png" width="19%" alt="Progression avec temps écoulé et temps restant">
  <img src="docs/screenshots/fr/4_settings.png" width="19%" alt="Paramètres avec la liste des langues">
  <img src="docs/screenshots/fr/5_language.png" width="19%" alt="Choix de la langue au premier démarrage">
</p>

## Fonctions

- **Sélection** de fichiers individuels, d’un dossier ou d’un dossier avec tous ses sous-dossiers – les sélections s’additionnent, les doublons sont détectés. Filtre facultatif par type de fichier (p. ex. `jpg, png`) ; tri par nom (ordre naturel) ou par date de modification.
- **Modes de renommage :** numérotation à la suite (avec redémarrage possible dans chaque dossier), rechercher-remplacer (avec option sans tenir compte de la casse), ajout d’un préfixe ou d’un suffixe.
- **Aperçu en direct** en deux sections repliables – « Seront renommés » et « Restent inchangés » – avec contrôle des conflits : noms cibles en double, fichiers existants, caractères non valides.
- **Échange sûr :** si anciens et nouveaux noms se recoupent, le renommage se fait en deux étapes via des noms temporaires.
- **Barre de progression** avec pourcentage, temps écoulé et temps restant estimé – dans l’app et dans la notification.
- **Travail en arrière-plan :** service de premier plan avec notification (y compris « Annuler ») qui continue quand vous quittez l’app ou éteignez l’écran, dans la limite de 6 heures fixée par Android pour ce type de tâche.
- **Boutons** pour vider la liste, réinitialiser une section, tout réinitialiser et quitter l’app.
- **11 langues :** anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe et ourdou. La langue se choisit au premier démarrage et se change ensuite via le menu ⋮ → Paramètres.
- **Journal de débogage :** un fichier `.txt` par utilisation (les 50 derniers sont conservés), à afficher, enregistrer ou partager via le menu ⋮. Actif pendant 24 heures après l’installation, puis seulement pendant une durée réglable après chaque démarrage (1 minute par défaut, jusqu’à permanent) ; activable aussi manuellement. Les plantages sont toujours enregistrés.

## Confidentialité et autorisations

- Aucune autorisation Internet, aucune publicité, aucun pistage, aucune bibliothèque tierce.
- Accès uniquement aux fichiers et dossiers que vous choisissez dans le sélecteur du système (Storage Access Framework).
- Les notifications et le service de premier plan servent uniquement à afficher la progression en arrière-plan.
- Les journaux de débogage restent sur l’appareil, sauf si vous les partagez vous-même.

## Compiler depuis les sources

Prérequis : JDK 17+ et SDK Android (plateforme 36). Dans le dossier du projet :

```
./gradlew assembleRelease
```

Sans fichier `keystore.properties`, l’APK de release est compilé sans signature. Pour le signer, placez votre keystore à côté d’un fichier `keystore.properties` contenant `storeFile`, `storePassword`, `keyAlias` et `keyPassword`.

## Structure du projet

| Fichier | Rôle |
|---|---|
| `MainActivity.java` | Interface, sélection, aperçu, progression et temps, menu, réinitialiser/quitter |
| `SettingsActivity.java` | Paramètres : langue, durée du journal de débogage |
| `LanguageActivity.java` | Choix de la langue au premier démarrage |
| `RenameService.java` | Service de premier plan qui effectue le renommage |
| `Planner.java, RenameRules.java` | Logique des noms, tri, contrôle des conflits (Java pur) |
| `DebugLog.java, LogProvider.java` | Journal de débogage à durée réglable, partage des fichiers |
| `LocaleHelper.java` | Langue de l’interface |
| `tools/i18n/` | Tables de traduction et générateur de res/values*/strings.xml |

## Licence

Licence Apache 2.0 – voir [LICENSE](LICENSE).
