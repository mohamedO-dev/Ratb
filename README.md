# سبٍح / Sabbeh

A native Android app for reading, reciting, and memorizing azkar. Offline-first,
Arabic-first, with no accounts, no backend, and no analytics.

> **Status: Milestone 4 complete.** The app supports books/azkar CRUD,
> Arabic-aware search, import, a labelled debug-only Hisn al-Muslim sample, and
> an offline reader with attached audio, local Arabic TTS, repeat, speed, media
> controls, font/tashkeel/hide-level controls, and light/dark/system themes. A
> pure JVM `ArabicTextMatcher` now provides deterministic normalization, word
> alignment, per-word feedback, scoring, and grade mapping. It is still not
> release-ready: ASR, recitation UI, review scheduling, Android Auto, and full
> reviewed content are later milestones.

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
- Audio resolver with attached-audio precedence and on-device TTS. Only local
  Arabic voices are used; TTS output is cached under app cache with a 200 MB cap.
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
- 70 JVM tests in total, plus Room/migration/import instrumentation tests and
  Compose navigation smoke tests; ktlint, detekt, and Android lint are
  configured.

## Modules

```
:app                 Compose UI, navigation, Hilt entry points, locale bootstrap
:domain              Pure Kotlin repository interfaces, repeat controller, TTS cache keys
:core:model          Shared domain models and validated settings defaults
:core:arabic         Arabic normalization, display stripping, tokenizer, matcher, and scoring
:core:scheduler      Review scheduler and session planner (starts M7)
:data                Room, DataStore, importers, repositories, future backup/ASR/audio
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

The app is smoke-tested on an API 36.1 emulator, including TTS, attached audio,
repeat, media controls, reader settings, and process-restart persistence. The
Xiaomi Mi 9T / Android 11 test device is documented, but its M2/M3 run remains
pending: MIUI still returns `INSTALL_FAILED_USER_RESTRICTED`. Specify
`ANDROID_SERIAL` when both are connected.

## Privacy and offline behavior

- No accounts, ads, analytics, or telemetry.
- No network permission is declared yet. It will be added only for the ASR model
  download in M5; cleartext traffic is disabled.
- Android backup is disabled; user-controlled JSON backup/restore arrives in M9.
- Audio recordings and transcripts are not stored by default (M5/M6).
- TTS uses only local, non-network voices. Synthesized audio stays in app-private
  cache storage and is never uploaded.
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
- [Audio playback and TTS](docs/AUDIO_PLAYBACK.md)
- [Device setup](docs/DEVICE_SETUP.md)
- [Third-party assets](docs/THIRD_PARTY.md)
- [Implementation plan](PLAN.md)

## License

No open-source license has been selected for the application code yet. Font
licenses and dependency licenses are listed in
[`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md); bundled font license texts are in
`app/src/main/assets/licenses/`.
