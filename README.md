<div align="center">

<img src="icon-preview.png" width="96" alt="Eikon icon">

# Eikon

Image editor for Android.

[![Release](https://img.shields.io/github/v/release/zedisspp/Eikon?style=flat-square&color=000000)](https://github.com/zedisspp/Eikon/releases)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-000000?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-000000?style=flat-square)

</div>

Eikon is a native Android editor built for design work on a phone: banners,
thumbnails and social media graphics. Portrait only, touch-first, with a
black, white and gray interface in light, dark and AMOLED themes.

## Features

- Layers with groups, masks, clipping, blend modes, opacity and layer effects
- PSD import and export, including groups, masks, effects and smart objects
- Brushes and eraser with hardness, stabilizer, symmetry and live preview
- Editable text layers with importable TTF/OTF fonts
- Transform with scale, rotation, perspective, mesh warp, snap guides and
  fine nudge controls
- Filters and adjustments with live preview, re-editable after applying
- Selection tools and on-device background removal
- Project gallery with folders, autosave and up to 200 undo steps
- Export to PNG, JPG, WebP, BMP, PSD, ICO and SVG at original resolution
- Full backup and restore of projects, settings, fonts and profile
- Interface in multiple languages, following the system language by default

## Install

Download `Eikon.apk` from the
[latest release](https://github.com/zedisspp/Eikon/releases/latest) and
install it. Requires Android 8.0 (API 26) or newer.

Updates are also available in the app under **Settings › Updates**.

## Build

Requires JDK 17 and Android SDK 35. The Gradle wrapper is included.

```bash
./gradlew assembleDebug
```

Release builds read the signing configuration from environment variables:

```bash
export EIKON_KEYSTORE_PATH=/path/to/your.keystore
export EIKON_KEYSTORE_PASSWORD=...
export EIKON_KEY_ALIAS=...
export EIKON_KEY_PASSWORD=...
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. Keystores and
passwords are never committed; `.gitignore` blocks them.

## Publishing a release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build the signed release APK and name it exactly `Eikon.apk`.
3. Create a GitHub release tagged `vX.Y.Z` and attach `Eikon.apk`.

The in-app updater checks the latest release of this repository and looks
for an asset named `Eikon.apk`, so the file name matters.

## Project layout

```
app/src/main/java/app/eikon/editor/
├── MainActivity.kt   UI: home, editor, panels, settings
├── Editor.kt         editing engine: layers, brushes, filters, export
├── Psd.kt            PSD import/export
├── PsdExtra.kt       PSD effects and smart objects
├── BgRemove.kt       background removal and smart selection
├── Packs.kt          .eikonpack packs (palettes, styles, brushes, themes)
├── Backup.kt         backup and restore
├── Updates.kt        in-app updates via GitHub Releases
├── I18n.kt           interface translations
└── SvgIco.kt         SVG and ICO export
```

Package `app.eikon.editor` · minSdk 26 · targetSdk 35

## Credits

- Interface font: [Inter](https://rsms.me/inter/), SIL Open Font License 1.1
  (see `INTER-LICENSE.txt`)
- Background removal: ML Kit by Google
