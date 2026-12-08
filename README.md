# رَطْب / Ratb

A native Android app for reading, counting, and memorizing azkar. It works
offline, is Arabic-first, and has no accounts, ads, analytics, or backend.

## Download

The latest release is always on the
[**Releases page**](https://github.com/mohamedO-dev/Ratb/releases/latest).

| Phone | APK |
| --- | --- |
| Most phones (arm64) — recommended | [**Download app-arm64-v8a-release.apk**](https://github.com/mohamedO-dev/Ratb/releases/download/v0.5.0/app-arm64-v8a-release.apk) |
| Older 32-bit phones | [Download app-armeabi-v7a-release.apk](https://github.com/mohamedO-dev/Ratb/releases/download/v0.5.0/app-armeabi-v7a-release.apk) |

- Version **0.5.0** — Android **8.0+** (API 26+).
- The APK includes the full bundled **Hisn al-Muslim** book.
- Speech recognition is optional; the on-device Nawah model (about 72 MB) is
  downloaded from inside the app.

> Upgrading from a debug build? Uninstall it first (debug and release APKs use
> different signing keys), or export a backup and restore it after installing.

## Install

1. Download the APK for your phone.
2. Open it from your Files or Downloads app.
3. If asked, allow **Install unknown apps** for the app you are installing from,
   then choose **Install** (Play Protect may warn; pick **Install anyway**).
4. Open **رَطْب / Ratb**.

Or install over USB:

```bash
adb install app-arm64-v8a-release.apk
```

On MIUI, enable **Developer options → Install via USB** if the install is
blocked.

## What it does

- **Azkar:** 132 categories and 322 azkar from Hisn al-Muslim, with full text,
  repeat count, and hadith reference.
- **Counting:** tap a card to count with vibration and a short tick, or count
  by voice.
- **Tasbih:** a large tap counter with a dhikr selector and a separate count for
  each dhikr.
- **Reader:** font size, tashkeel toggle, night mode, and audio playback for
  recordings you attach.
- **Recite mode:** per-word feedback on a recitation using on-device speech
  recognition, with scores and review scheduling.
- **Library:** import TXT/CSV/JSON, edit and reorder books, search in Arabic.
- **Backup and reminders:** local JSON backup/restore and daily review
  reminders.
- **Android Auto:** browse and play azkar as a media app.

## Speech recognition

| Engine | Notes |
| --- | --- |
| **Nawah** (default) | On-device ONNX model, small Arabic model, works offline. |

The old Vosk engine is no longer selectable in Settings; its code and catalog
entries remain for rollback. The Android system recognizer and the experimental
Quran ASR model were removed.

Models are downloaded on demand, verified by SHA-256, and can be deleted from
Settings. See [ASR evaluation](docs/ASR_EVALUATION.md).

## Privacy

- No accounts, ads, analytics, or telemetry.
- The network is used only for the optional ASR model download.
- Speech stays on the device for local engines; transcripts are never logged.
- Recordings are off by default and stay app-private when enabled.

## Build from source

Requires JDK 21 and Android SDK 37.

```bash
export JAVA_HOME=/opt/android-studio/jbr   # or any JDK 21
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

Release builds are signed when a gitignored `keystore.properties` exists; see
[Versioning and releases](docs/VERSIONING.md) and the
[release checklist](docs/RELEASE_CHECKLIST.md).

### Tests

```bash
./gradlew test
./gradlew ktlintCheck detekt lintDebug
./gradlew :app:assembleDebug
```

## Bundled content

The Hisn al-Muslim book is bundled in `data/src/main/assets/content/`
(`contentVersion` 5) and seeded as a read-only book on first launch. It comes
from the MIT-licensed
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) dataset and is
built with `tools/build_hisn_bundle.py`.

The text is machine-converted and has not yet been reviewed by a qualified
reviewer. Corrections are welcome through the issue tracker. See
[`docs/CONTENT_MANIFEST.md`](docs/CONTENT_MANIFEST.md) for provenance and
checksums.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Content pipeline](docs/CONTENT_PIPELINE.md)
- [Import formats](docs/IMPORT_FORMATS.md)
- [Arabic matching](docs/ARABIC_MATCHING.md)
- [Audio playback](docs/AUDIO_PLAYBACK.md)
- [ASR evaluation](docs/ASR_EVALUATION.md)
- [Android Auto](docs/ANDROID_AUTO.md)
- [Device setup](docs/DEVICE_SETUP.md)
- [Privacy](docs/PRIVACY.md)
- [Changelog](CHANGELOG.md)

## License

No open-source license has been selected for the application code yet. Font and
dependency licenses are listed in [`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md).
