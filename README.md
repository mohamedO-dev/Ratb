# رَطْب / Ratb

A native Android app for reading, reciting, and memorizing azkar. Offline-first,
Arabic-first, with no accounts, no backend, and no analytics.

The app opens on **الأذكار / Azkar**, a grouped grid of 132 categories and 309
azkars from Hisn al-Muslim. Each category opens its azkars in full, with a repeat
counter and a hadith reference, and can be counted by tap or by voice. A
**Tasbih** tab provides a large tap counter with a dhikr selector and optional
voice counting, and the reader supports font size, tashkeel, and night mode. A
recite mode gives per-word feedback on a recitation using an on-device ASR
engine.

> **Status: actively developed, not release-ready.** The bundled azkar are
> machine-converted and have **not** been reviewed by a qualified reviewer,
> release signing is not configured, on-device ASR latency has not been measured
> on arm64 hardware, and the Android Auto DHU run is pending.

**Version 0.2.0** (`versionCode` 200). What changed in each version is in
[`CHANGELOG.md`](CHANGELOG.md); the version scheme, `versionCode` formula, and
release/tag steps are in [`docs/VERSIONING.md`](docs/VERSIONING.md).

## Contents

- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [Build from source](#build-from-source)
- [Modules](#modules)
- [Tests and quality gates](#tests-and-quality-gates)
- [ASR engines](#asr-engines)
- [Privacy and offline behavior](#privacy-and-offline-behavior)
- [Bundled content](#bundled-content)
- [Documentation](#documentation)
- [License](#license)

## Features

### Azkar

- Grouped two-column category cards with thematic headings (morning/evening,
  sleep/waking, prayer, food, travel, illness, protection, daily life, nature).
- Full zekr text, repeat count, and hadith reference; tapping a card counts the
  repetition and vibrates, with a longer vibration when the count completes.
  Finishing a zekr moves the list on to the next zekr that still needs counting.
- **Voice counting:** a fixed microphone button starts continuous listening. The
  first zekr that still needs repetitions is highlighted, recognized words
  accumulate across pauses, and a repetition is counted as soon as the live
  partial decode passes the match threshold (70%, or 60% in tolerant mode). The
  list follows the zekr being counted and advances when it completes. Manual
  taps and voice share the same counters, which survive rotation.
- Matching ignores tashkeel and hamza variants; transcripts are never logged or
  persisted.

### Tasbih

- Large tap circle with a dhikr selector (سبحان الله، الحمد لله، الله أكبر،
  لا إله إلا الله، أستغفر الله…).
- Targets of 33, 99, 100, 1000, or free count, and a separate counter for each
  dhikr: switching the selected dhikr shows that dhikr's own count, and reset
  clears only the selected one.
- A fixed microphone button adds continuous voice counting; the recognized dhikr
  is selected and counted automatically. Every counter starts from zero when the
  app opens; transcripts stay in memory only.

### Reader and recite

- Reader pager over a book's azkars with font size, tashkeel toggle,
  deterministic hide levels, reveal, night mode, and persistent defaults.
- Audio playback for user-attached recordings (Media3, 0.5×–2.0× speed, media
  notification, headset controls); no speech synthesis.
- Recite mode colors the zekr text: green for a correct word, amber with an
  underline for a near match, red for a missed or wrong word, plus score, pass
  indicator, and grade. Results feed the review scheduler.
- Optional recording retention keeps one app-private WAV per attempt, removed on
  retry, delete, cancel, or failure.
- Book and zekr CRUD, reorder, read-only bundled books, Arabic-aware search, and
  TXT/CSV/JSON import with preview and warnings.
- Versioned JSON backup/restore (books, azkars, progress, review logs, daily
  stats; audio is not copied) with merge or replace import.
- Daily review reminders through WorkManager, with Android 13+ notification
  permission requested only when reminders are enabled.
- Browse and playback on Android Auto as a media app (no voice actions or
  continuous ASR in the car).

### Font size

**Settings → حجم الخط / Font size** offers six sizes from **18 to 40 sp**,
selected with clearly labelled **تصغير / Smaller** and **تكبير / Larger**
buttons. The default is **24 sp**: Amiri for zekr text sits just above the
IBM Plex Sans Arabic UI copy in visual weight, so azkar no longer dwarf the rest
of the screen. The setting also nudges the app typography gently (0.97×–1.08×).

## Requirements

- Android **8.0 (API 26)** and above, including **Android 11 and newer**.
- An arm64 device for the recommended APK; 32-bit (`armeabi-v7a`) and x86
  emulator builds are also produced.
- No account, no Google Play Services requirement, and no network connection
  except for the optional ASR model download and the opt-in system recognizer.

## Installation

There is no Play Store listing yet, so you install Ratb from an APK you build
or receive from whoever built it (see [Build from source](#build-from-source)).
No account is needed, and once installed the app works fully offline.

### 1. Get the right APK

Builds are split per ABI — there is no universal APK — and land in
`app/build/outputs/apk/`:

| File | ABI | Size |
|---|---|---|
| `app-arm64-v8a-debug.apk` | arm64 (recommended) | 71 MB |
| `app-armeabi-v7a-debug.apk` | 32-bit ARM | 60 MB |
| `app-x86_64-debug.apk` | x86_64 emulator | 80 MB |
| `app-x86-debug.apk` | x86 emulator | 78 MB |

Use `app-arm64-v8a-debug.apk` unless you know the phone is 32-bit (the x86 files
are only for emulators). Debug APKs are signed with the standard debug key, so
they install and can be shared directly. Budget the 71 MB APK plus the 71.8 MB
Nawah model if you want on-device recognition.

The release build is smaller (`app-arm64-v8a-release-unsigned.apk`, 50 MB) but
is unsigned, so it cannot be installed until it is signed; see
[`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md).

### 2. Install it on the phone

**Over USB with `adb`:**

```bash
adb install app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

If the phone answers `INSTALL_FAILED_USER_RESTRICTED` (common on MIUI), enable
**Developer options → Install via USB** and keep the screen unlocked during the
install. Cable, udev, and wireless-debugging details are in
[Device setup](docs/DEVICE_SETUP.md).

**Without a cable:** copy the APK to the phone (USB file transfer, cloud drive,
chat app), open it from the Files app, and follow the prompts. Android 8 and
newer ask you to allow **Install unknown apps** for the app you are installing
from (Files, Chrome, …) before the package installer opens. Play Protect may
offer a warning; choose **Install anyway**.

### 3. First launch

- The interface opens in **Arabic** and can be switched in
  **Settings → لغة الواجهة / Interface language**; zekr text stays Arabic either
  way.
- The Hisn al-Muslim book is seeded as a read-only book on first launch, and app
  upgrades refresh it in place. Your own books, progress, and review history sit
  next to it.
- No permissions are requested up front: the microphone is asked for only when
  you first start voice counting or recite mode, and notifications only when you
  enable review reminders.
- Continuous recognition runs on-device. The **Nawah** model downloads from
  **Settings → التعرف على الصوت / Speech recognition** (Wi-Fi-only by default),
  is verified per file by SHA-256, and can be deleted again from the same screen.
- Zekr text starts at **24 sp**; change it in **Settings → حجم الخط / Font size**.

### 4. Update or remove it

- A newer APK installs over the old one and keeps your books and progress, as
  long as both APKs are signed with the same key — every debug build qualifies.
- A release build uses a different key than a debug build, so switching between
  them fails with *App not installed*. Uninstall first, which deletes app data,
  or export **Settings → النسخ الاحتياطي / Backup** and import it afterwards.
- Uninstalling removes the app, its copy of the bundled book, and any downloaded
  ASR models; attached recordings stay where they are on the device.

## Build from source

```bash
export JAVA_HOME=/opt/android-studio/jbr   # or any JDK 21
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew :app:assembleDebug
./gradlew :app:installDebug
adb shell am start -n com.ratb.app/.MainActivity
```

`local.properties` must point to your SDK (`sdk.dir=...`) and is not committed.
The wrapper pins Gradle **9.4.1**; the build uses compile/target SDK **37** and
min SDK **26**.

## Modules

```
:app                 Compose UI, navigation, Hilt entry points, locale bootstrap
:domain              Pure Kotlin repository interfaces, repeat controller, cache keys
:core:model          Shared domain models and validated settings defaults
:core:arabic         Arabic normalization, display stripping, tokenizer, matcher, scoring
:core:scheduler      Review scheduler and session planner
:data                Room, DataStore, importers, repositories, ASR engines, downloads
```

`app → domain, data, core:*`; `data → domain, core:*`; `core:arabic →
core:model`. Pure modules have no Android dependency. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Tests and quality gates

```bash
./gradlew test                 # JVM unit tests
./gradlew ktlintCheck detekt lintDebug
./gradlew :app:assembleDebug
```

Instrumentation tests need a device or emulator:

```bash
./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

JVM tests cover the Arabic matcher (including 100% branch coverage gate on
`:core:arabic`), scheduler and planner, import formats, content parsing, azkar
grouping and voice tracking, tasbih phrase detection, settings validation, and
recite ViewModel flows. The app is smoke-tested on an API 36.1 emulator; on-phone
Nawah latency and memory are still unmeasured on arm64.

## ASR engines

| Engine | Notes |
|---|---|
| **Nawah** (default) | On-device ONNX export of Nawah-ASR-60M (71.8 MB bundle), greedy TDT decoding, bundled Kaldi fbank. 8.3% WER / 2.7% CER on twelve Arabic clips, emulator RTF 0.03. |
| Vosk | On-device, selectable, labelled low-accuracy for Quranic recitation. |
| Android system recognizer | Opt-in only; Settings warns it may use the network. |

Models are downloaded on demand, verified per file by SHA-256, installed
atomically, and deleted cleanly. See
[`docs/ASR_EVALUATION.md`](docs/ASR_EVALUATION.md).

## Privacy and offline behavior

- No accounts, ads, analytics, or telemetry.
- Network is used only for the ASR model download and the opt-in system
  recognizer. Cleartext traffic is disabled.
- Android system backup is disabled; JSON backup/restore is a user-controlled
  local file.
- Speech audio stays on the device for local engines, and transcripts are
  matched in memory and never logged. A recite attempt stores only its score,
  grade, duration, and review metadata.
- Recordings are off by default; when enabled, they remain app-private.
- Attached recordings are read in place from the persisted SAF URI and are never
  copied or uploaded.

## Bundled content

The full Hisn al-Muslim book from the MIT-licensed
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) dataset is
bundled in `data/src/main/assets/content/` (`contentVersion` 3) and seeded as a
read-only book on first launch; upgrades refresh it in place. It is generated
reproducibly by `tools/build_hisn_bundle.py` and validated with
`tools/validate_content.py`.

The text is **not** approved for release: it still needs review by a qualified
person before shipping. See
[`docs/CONTENT_MANIFEST.md`](docs/CONTENT_MANIFEST.md) for provenance and
checksums, [`docs/CONTENT_PIPELINE.md`](docs/CONTENT_PIPELINE.md) for the gate,
and [`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md) for licenses.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Content pipeline](docs/CONTENT_PIPELINE.md)
- [Content manifest](docs/CONTENT_MANIFEST.md)
- [Import formats](docs/IMPORT_FORMATS.md)
- [Arabic matching](docs/ARABIC_MATCHING.md)
- [Audio playback](docs/AUDIO_PLAYBACK.md)
- [ASR evaluation](docs/ASR_EVALUATION.md)
- [Android Auto](docs/ANDROID_AUTO.md)
- [Device setup](docs/DEVICE_SETUP.md)
- [Privacy](docs/PRIVACY.md)
- [Changelog](CHANGELOG.md)
- [Versioning and releases](docs/VERSIONING.md)
- [Release checklist](docs/RELEASE_CHECKLIST.md)
- [Implementation plan](PLAN.md)

## License

No open-source license has been selected for the application code yet. Font and
dependency licenses are listed in [`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md);
bundled font license texts are in `app/src/main/assets/licenses/`.
