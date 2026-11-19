# سبٍح / Sabbeh

A native Android app for reading, reciting, and memorizing azkar. Offline-first,
Arabic-first, with no accounts, no backend, and no analytics.

> **Status: Milestone 1 complete.** The project builds, the database schema is
> exported, the Arabic RTL shell runs, and the M1 tests pass. The app is not
> release-ready: reader, search, ASR, review scheduling, and bundled content are
> later milestones.

## What exists in M1

- Kotlin + Jetpack Compose Material 3 app shell with four destinations:
  Today, Library, Stats, Settings.
- Arabic is the default locale; English is available from Settings. The switch
  is persisted and the activity is recreated with the chosen layout direction.
- Amiri (display/zekr text) and Noto Naskh Arabic (UI copy) bundled under the
  SIL Open Font License.
- Room v1 schema with books, azkar, progress, review logs, and daily stats;
  foreign keys cascade; schema JSON committed under `data/schemas/`.
- Typed Preferences DataStore settings with validation and reset defaults.
- Hilt dependency injection, pure JVM modules for domain/arabic/scheduler.
- Content validation tooling and a documented review gate; **no azkar text is
  bundled yet**.
- JVM tests, Room instrumentation tests, and a Compose navigation smoke test;
  RTL/English switching was manually smoke-tested; ktlint, detekt, and Android\n  lint are configured.

## Modules

```
:app                 Compose UI, navigation, Hilt entry points, locale bootstrap
:domain              Pure Kotlin repository interfaces and domain contracts
:core:model          Shared domain models and validated settings defaults
:core:arabic         Arabic normalization and matcher (implementation starts M4)
:core:scheduler      Review scheduler and session planner (starts M7)
:data                Room, DataStore, mappers, future importers/backup/ASR/audio
```

`app → domain, data, core:*`; `data → domain, core:*`; pure modules have no
Android dependency. See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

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
```

Instrumentation tests require a connected device or emulator:

```bash
./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest
```

The app was smoke-tested on an API 36.1 emulator and is designed for the
Xiaomi Mi 9T / Android 11 test device described in
[`docs/DEVICE_SETUP.md`](docs/DEVICE_SETUP.md).

## Privacy and offline behavior

- No accounts, ads, analytics, or telemetry.
- No network permission is declared yet. It will be added only for the ASR model
  download in M5; cleartext traffic is disabled.
- Android backup is disabled; user-controlled JSON backup/restore arrives in M9.
- Audio recordings and transcripts are not stored by default (M5/M6).

## Content gate

Bundled azkar are treated as a release-gated asset:

1. Verify the source, license, and checksum.
2. Validate the candidate with `tools/validate_content.py`.
3. Obtain review by a qualified person.
4. Record attribution and review status in the content manifest.
5. Only then bundle and release.

No candidate text is copied from memory. The current candidate is
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) (MIT), but it
has **not** passed the qualified review gate. See
[`docs/CONTENT_PIPELINE.md`](docs/CONTENT_PIPELINE.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Content pipeline](docs/CONTENT_PIPELINE.md)
- [Device setup](docs/DEVICE_SETUP.md)
- [Third-party assets](docs/THIRD_PARTY.md)
- [Implementation plan](PLAN.md)

## License

No open-source license has been selected for the application code yet. Font
licenses and dependency licenses are listed in
[`docs/THIRD_PARTY.md`](docs/THIRD_PARTY.md); bundled font license texts are in
`app/src/main/assets/licenses/`.
