# سبٍح / Sabbeh

A native Android app for reading, reciting, and memorizing azkar. Offline-first,
Arabic-first, with no accounts, no backend, and no analytics.

> **Status: Milestone 9 implemented (2026-11-21).** The app has books/azkar
> CRUD, Arabic-aware search and import, an offline reader with attached-audio
> playback, a pure Arabic matcher, and on-device whisper/Vosk recitation checks
> with per-word feedback. The review scheduler, Today dashboard, recap session,
> and reminders arrived in M7; browse/playback on Android Auto in M8; and
> statistics, JSON backup/restore, first-launch onboarding, an R8 release build,
> and privacy/release docs in M9.
>
> **Not release-ready yet:** bundled azkar still need qualified review, release
> signing is not configured, the M8/M9 device, DHU, accessibility, backup
> round-trip, and full offline runs are pending, and the optional Nawah-ASR
> on-device engine is not integrated.

## What exists in M9

- Statistics screen with 30-day totals, streak, learning/mastered counts, recent
  days, and per-book mastery.
- Backup and restore: a versioned JSON file (books, azkar, progress, review logs,
  daily stats; audio is not copied) with merge or replace import.
- First-launch onboarding, and settings are loaded before routing so it does not
  flash for returning users.
- R8-minified release build (JNI keep rule for whisper) plus
  [`docs/PRIVACY.md`](docs/PRIVACY.md) and
  [`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md).

## What exists in M8

- `PlaybackService` is a Media3 `MediaLibraryService`: Android Auto can browse
  books → azkar, play an attached recording with standard transport controls,
  and use media voice search over normalized Arabic text.
- The browse tree is pure `:domain` code with unit tests; unrecorded azkar are
  browsable but not playable because there is no synthesis.
- Manifest Auto metadata and [`docs/ANDROID_AUTO.md`](docs/ANDROID_AUTO.md)
  (policy, DHU setup, limitations). The DHU run is still pending because the SDK
  extra is not installed on this workstation.

## What exists in M7

- Pure `:core:scheduler`: near steps (1 min, 10 min, 1 h, same evening), SM-2
  far repetition with a 1/3/7/14/30/60/120-day ramp, lapse relearning, mastery
  at 90 days, seeded interval fuzz, study-day boundaries, and a session planner
  with per-day new/review caps and in-session `AGAIN` reinsertion.
- Today dashboard with new/learning/due counts, streak, and reviewed-today
  count; review session with concealment/reveal, four grades, a summary, and
  transactional progress + review-log + daily-stat writes.
- Recitation results now feed the scheduler; scheduler caps, day-start hour,
  reminder hour, and notification opt-in are editable in Settings.
- Daily WorkManager reminder with a notification channel; Android 13+ permission
  is requested when reminders are enabled.

- whisper.cpp v1.9.5 vendored into `:data` and built through CMake/NDK for
  `arm64-v8a` and `x86_64`; only the CPU backend is enabled. A JNI wrapper loads
  the GGML model once, decodes 16 kHz mono PCM16, and releases it through the
  shared model cache.
- Whisper is the default engine with `ggml-small-q5_1.bin` (181 MB download).
  The model catalog carries a format per entry, and the installer handles both
  Vosk ZIP trees and single-file GGML models.
- Non-streaming whisper sessions publish throttled partial decodes while
  capturing and one final decode when the utterance ends. Vosk and the Android
  system recognizer remain selectable; Vosk is labelled low-accuracy.
- Recite mode: microphone permission flow, live amplitude/partial transcript,
  final transcript matched in memory, per-word green/amber/red/gray feedback for
  expected and transcript words, score, pass indicator, grade, concealment and
  reveal, and retry. Attempts are saved to the existing review log with
  `ReviewMode.RECITE`; transcript text is not persisted.
- Optional recording retention writes app-private 16 kHz mono WAV files only
  when the setting is enabled. Starting a retry or deleting an attempt removes
  the previous recording, and canceled/failed sessions leave no file behind.
- ASR settings now filter the model catalog by engine, switch the default model
  when the engine changes, and expose the recording-retention toggle.
- 188 JVM tests (0 failures), including GGML install/checksum/path handling,
  WAV writing, PCM buffering, concealment determinism, per-word feedback
  grouping, and recite ViewModel matching/save/recording flows.

## What exists in M5

- `SpeechRecognizerEngine` contract with `AsrEvent` partial/final/amplitude and
  typed failures, plus a 16 kHz `AudioRecord` capture loop, energy-based silence
  timeout, maximum utterance length, and permission handling.
- Vosk engine backed by a reusable model cache that loads off the main thread
  and releases the native model after an idle timeout; Android
  `SpeechRecognizer` fallback with an explicit network/privacy warning.
- In-app model manager: pinned HTTPS catalog, Wi-Fi-only default, progress,
  pause/resume via `Range` + `If-Range`, SHA-256 verification, free-space check,
  atomic extraction, cancel/delete, and corruption recovery. Downloads run in an
  application-scoped coroutine and survive navigation.
- ASR section in Settings (engine, model catalog, download state, delete/make
  active, Wi-Fi-only toggle) and a microphone test screen reachable from it.
- `INTERNET`/`ACCESS_NETWORK_STATE`/`RECORD_AUDIO` permissions; network is used
  only for the model download and cleartext traffic stays disabled.
- `VoskFileTranscriber` + WAV reader for offline evaluation, an instrumented
  on-device benchmark, and a desktop benchmark for Vosk and whisper.cpp.
- Measured evaluation in [`docs/ASR_EVALUATION.md`](docs/ASR_EVALUATION.md):
  whisper.cpp small q5_1 wins at 16.7% WER / 5.9% CER, while Vosk small and
  MGB-2 score 95.8% / 77.1%. M6 default is whisper.cpp small; Vosk stays
  selectable but is labelled low-accuracy for Quranic recitation.

## What exists in M4

- Kotlin + Jetpack Compose Material 3 app with Today, Library, Stats, and
  Settings destinations.
- Arabic is the default locale; English is available from Settings. The switch
  is persisted and the activity is recreated with the chosen layout direction.
- Amiri (display/zekr text) and Noto Naskh Arabic (UI copy) bundled under the
  SIL Open Font License.
- Room **v2** with books, azkar, progress, review logs, and daily stats; foreign
  keys cascade; v1→v2 migration and exported schemas committed under
  `data/schemas/`.
- Book and zekr CRUD, reorder, delete confirmation, read-only bundled books, and
  attribution/report-error UI.
- Tashkeel-insensitive Arabic search over normalized book and zekr shadow
  columns, with escaped SQL `LIKE` wildcards and debounced library search.
- TXT, CSV, and JSON import with preview, warnings/errors, file-size limits, and
  a single transactional write. See
  [`docs/IMPORT_FORMATS.md`](docs/IMPORT_FORMATS.md).
- A **debug-only, unreviewed** 3-zekr Hisn al-Muslim sample from an MIT-licensed
  dataset, seeded once under a stable `bundledKey`. Release builds omit it. See
  [`docs/CONTENT_MANIFEST.md`](docs/CONTENT_MANIFEST.md).
- Reader pager over a book's azkar, with font size, tashkeel toggle, deterministic
  hide levels, reveal, night mode, and persistent reader defaults.
- Audio playback for user-attached recordings. The reader plays the recording
  attached to a zekr and reports a clear error when none is attached; there is no
  speech synthesis.
- Media3 ExoPlayer + `MediaSessionService` playback, speed 0.5×–2.0×, a tested
  repeat state machine, media notification, and headset/notification controls.
- Audio attachment for user books via persistable SAF URI, with broken-file
  handling and removal.
- Typed Preferences DataStore settings with validation and reset defaults.
- Pure `ArabicTextMatcher` with NFKC normalization, tashkeel/digit/variant
  folding, source-indexed tokenization, Needleman–Wunsch word alignment,
  near-match credit, extra-word penalties, pass/grade output, and validated
  `MatcherConfig`/`GradeThresholds`. No Android dependency. See
  [`docs/ARABIC_MATCHING.md`](docs/ARABIC_MATCHING.md).
- Matching and search normalization share a parity-tested default pipeline;
  configured options can preserve ta-marbuta or remove standalone hamza.
- 44 `:core:arabic` tests cover normalization, tokenization, similarity,
  alignment, scoring, grade boundaries, config validation, and seeded randomized
  cases. JaCoCo branch coverage is 199/199 (100%), above the 90% target.
- Room/migration/import instrumentation tests and Compose navigation smoke
  tests; ktlint, detekt, and Android lint are configured.

## Modules

```
:app                 Compose UI, navigation, Hilt entry points, locale bootstrap
:domain              Pure Kotlin repository interfaces, repeat controller, cache keys
:core:model          Shared domain models and validated settings defaults
:core:arabic         Arabic normalization, display stripping, tokenizer, matcher, and scoring
:core:scheduler      Review scheduler and session planner (starts M7)
:data                Room, DataStore, importers, repositories, ASR engines, download/install
```

`app → domain, data, core:*`; `data → domain, core:*`; `core:arabic →
core:model`; pure modules have no Android dependency. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Toolchain

- JDK 21 (Android Studio JBR at `/opt/android-studio/jbr` on this machine)
- Android SDK platform **37.0**, build-tools **37.0.0**
- `compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`
- Gradle **9.4.1** (wrapper committed)
- AGP **9.2.0** with built-in Kotlin **2.2.10**
- Compose BOM **2026.09.00**, Hilt **2.60.1**, Room **2.8.5**
- KSP **2.2.10-2.0.2**
- ktlint **14.2.0**, detekt **1.23.8**

KSP currently registers generated sources through `kotlin.sourceSets`; AGP 9
built-in Kotlin requires `android.disallowKotlinSourceSets=false`. Remove that
flag when KSP moves to the `android.sourceSets` API.

## Build and run

```bash
export JAVA_HOME=/opt/android-studio/jbr
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew :app:assembleDebug
./gradlew :app:installDebug
adb shell am start -n com.sabbeh.app/.MainActivity
```

`local.properties` must point to your SDK (`sdk.dir=...`) and is not committed.

## Tests and quality gates

```bash
./gradlew test                 # JVM tests
./gradlew ktlintCheck detekt lintDebug
./gradlew :app:assembleDebug

# Opt-in coverage verification (JaCoCo; 90% branch target for :core:arabic)
./gradlew :core:arabic:test -Pcoverage :core:arabic:jacocoTestCoverageVerification
```

Instrumentation tests require a connected device or emulator:

```bash
./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

The app is smoke-tested on an API 36.1 emulator, including attached audio,
repeat, media controls, reader settings, process-restart persistence, and the
M5 model download/transcription benchmark. The 2026-11-23 M9 pass also covered
first-launch onboarding and its persistence, the statistics screen, backup
export plus merge/replace import, the navigation instrumentation test, and an
R8 release install/launch. M6 recite/whisper flows are covered by JVM tests;
on-phone whisper latency and memory are still unmeasured because the Xiaomi
Mi 9T / Android 11 test device continues to reject installs with MIUI
`INSTALL_FAILED_USER_RESTRICTED` while locked. Specify `ANDROID_SERIAL` when
more than one device is connected.

## Privacy and offline behavior

- No accounts, ads, analytics, or telemetry.
- Network is used only for the ASR model download, plus the opt-in Android
  system recognizer (Settings warns that it may use the network). Cleartext
  traffic is disabled and no telemetry endpoint exists. Speech audio never
  leaves the device when a downloaded local model is used.
- Android system backup is disabled; user-controlled JSON backup/restore is
  available from Settings and stays a local file.
- Recitation transcripts are matched in memory and are never logged. A recite
  attempt stores only its score, grade, duration, and review metadata.
- Audio recordings are off by default. When "save recordings" is enabled, the
  app keeps one app-private WAV per completed recite attempt; retrying or
  deleting the attempt removes it, and canceled/failed sessions delete it too.
  Android backup is disabled, so these files are not backed up. The benchmark
  writes transcripts only for public test audio pushed by the developer.
- Attached recordings are read in place from the persisted SAF URI and are never
  copied or uploaded.
- The media notification requires Android 13 notification permission; playback
  itself remains local.

## Content gate

Bundled azkar are treated as a release-gated asset:

1. Verify the source, license, and checksum.
2. Validate the candidate with `tools/validate_content.py`.
3. Obtain review by a qualified person.
4. Record attribution and review status in the content manifest.
5. Only then bundle and release.

No candidate text is copied from memory. The current candidate is
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) (MIT), but it
has **not** passed the qualified review gate. Only the labelled 3-zekr debug
sample is present; release builds contain no azkar text. See
[`docs/CONTENT_PIPELINE.md`](docs/CONTENT_PIPELINE.md) and
[`docs/CONTENT_MANIFEST.md`](docs/CONTENT_MANIFEST.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Content pipeline](docs/CONTENT_PIPELINE.md)
- [Content manifest](docs/CONTENT_MANIFEST.md)
- [Import formats](docs/IMPORT_FORMATS.md) (and `docs/import-schema.json`)
- [Arabic matching](docs/ARABIC_MATCHING.md)
- [Audio playback](docs/AUDIO_PLAYBACK.md)
- [ASR evaluation](docs/ASR_EVALUATION.md)
- [Device setup](docs/DEVICE_SETUP.md)
- [Third-party assets](docs/THIRD_PARTY.md)
- [Implementation plan](PLAN.md)

## License

No open-source license has been selected for the application code yet. Font
licenses and dependency licenses are listed in
[`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md); bundled font license texts are in
`app/src/main/assets/licenses/`.
