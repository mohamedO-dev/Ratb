# Architecture

## Goals

- Offline-first and privacy-preserving: Room and on-device processing are the
  default; no account or backend.
- Arabic RTL by default, with English as a secondary interface language.
- Pure, testable core logic for Arabic matching and review scheduling.
- A data model that survives import, backup, and content updates without losing
  user progress.

## Module graph

```text
:app
 ├── :domain
 ├── :data
 ├── :core:model
 ├── :core:arabic
 └── :core:scheduler

:data
 ├── :domain
 └── :core:model

:domain
 └── :core:model, :core:arabic, :core:scheduler

:core:arabic
 └── :core:model
```

`core:model`, `core:arabic`, `core:scheduler`, and `domain` are Kotlin/JVM
modules. They target JVM 17 and have no Android dependency. Android libraries
are limited to `:data` and `:app`.

## Data flow

```text
Compose screen
  → ViewModel (StateFlow<UiState>, events)
  → use case
  → repository interface (:domain)
  → repository implementation (:data)
  → Room / DataStore / file / ASR / audio
```

Room is the source of truth. Observable reads return `Flow`; writes are
`suspend` and will be transactional where a logical operation spans tables.
ViewModels will expose one immutable UI state plus one-off effects.

M2 adds repository implementations, import parsing/validation, transactional
content writes, book/zekr CRUD and reorder, Arabic-normalized search, and the
library/book/editor/import Compose flows. M3 adds the reader flow:

```text
ReaderScreen → ReaderViewModel → AudioResolver → attached SAF URI
                              → PlaybackConnection
                              → MediaController
                              → PlaybackService (MediaSessionService + ExoPlayer)
```

`AudioResolver` returns the recording attached to the zekr and never synthesizes
speech. `PlaybackConnection` is a Hilt singleton so playback survives reader
navigation; the media session keeps the notification and external controls
alive. See [AUDIO_PLAYBACK.md](AUDIO_PLAYBACK.md).

M4 adds the pure matching pipeline in `:core:arabic`:

```text
expected text ─┐
               ├─ ArabicTokenizer (NFKC + normalization, source indices)
transcript ────┘
               → Needleman–Wunsch alignment (normalized Levenshtein cost)
               → AlignmentCounts + score + pass/grade
               → MatchResult (per-word status/similarity + token lists)
```

`ArabicTextMatcher` has no Android, clock, randomness, or I/O dependency. Its
default normalization is parity-tested against the Room search pipeline.
`MatcherConfig` validates pass/grade thresholds and exposes `GradeThresholds`;
the UI consumes the shared `RecallGrade` from `:core:model` in M6. See
[ARABIC_MATCHING.md](ARABIC_MATCHING.md).

M5 adds the speech layer:

```text
AsrTestScreen → AsrTestViewModel → AsrEngineFactory
                                     ├── NawahSpeechRecognizerEngine
                                     │     └── AudioRecord 16 kHz → fbank → ONNX encoder,
                                     │         decoder, joiner (greedy TDT)
                                     ├── VoskSpeechRecognizerEngine
                                     │     └── AudioRecord 16 kHz → Vosk Recognizer
                                     └── SystemSpeechRecognizerEngine
                                           └── SpeechRecognizer (may use network)

Settings → AsrSettingsCard → AsrSettingsViewModel
                              → AsrModelRepository (FileAsrModelRepository)
                                   ├── ModelDownloader (Range/If-Range, resume)
                                   ├── ModelInstaller (SHA-256, atomic unzip)
                                   └── ModelStore (app files/asr-models)
```

`SpeechRecognizerEngine` exposes a cold `Flow<AsrEvent>` of `Ready`, `Partial`,
`Final`, `Amplitude`, `SilenceTimeout`, and `Error`. Capture and model loading
run on background dispatchers; each engine's model cache (`VoskModelCache`,
`NawahModelCache`) keeps one loaded model per path and unloads it after the
shared idle timeout. The Nawah cache loads the fbank graph
from the APK assets and the three ONNX graphs from the installed bundle. The model download is owned by an
application-scoped repository so it survives Settings navigation; model files
are never bundled in the APK. Network is used only by the downloader. See
[ASR_EVALUATION.md](ASR_EVALUATION.md).

## Room v2

All IDs are strings (UUIDs) so they survive JSON backup/restore. Time values are
stored as UTC epoch milliseconds; daily study dates are local epoch days.

| Table | Purpose | Important constraints |
|---|---|---|
| `books` | User and bundled books | `bundledKey` unique when non-null |
| `azkar` | Individual azkar | FK `bookId → books.id` cascade; `(bookId, orderIndex)` index; `(bookId, sourceKey)` unique when source key is non-null |
| `zekr_progress` | Scheduler state per zekr | FK `zekrId → azkar.id` cascade; due/state indices |
| `review_logs` | Attempt history | FK `zekrId → azkar.id` cascade; recent/review-time indices |
| `daily_stats` | Aggregates per local study day | Epoch-day primary key |

Book `titleNormalized`, `authorNormalized`, and `descriptionNormalized`, and
azkar `arabicTextNormalized`, `translationNormalized`, and `categoryNormalized`
are derived, hidden shadow columns used for tashkeel-insensitive search. They
are filled by `ArabicNormalizer` on every write, including import and seed.

Version 2 adds the normalized columns to v1 via `MIGRATION_1_2`. Existing rows
receive empty normalized values, which is safe for the empty v1 database shipped
in M1; new writes repopulate them. Both schema JSON files are committed.

### Search decision

The plan originally proposed FTS4 tables. M2 ships normalized columns plus
escaped `LIKE` queries in the DAOs instead:

- The expected bundled dataset is small (hundreds to a few thousand azkar).
- String UUID primary keys make Room's content-backed FTS mapping awkward, and a
  manually synchronized FTS table adds a second source of truth.
- The repository interface isolates search, so an FTS table can be introduced in
  a later migration if measurements justify it.

Queries normalize the user query with the same pipeline used to populate the
shadow columns and escape SQL `LIKE` wildcards. Library search debounces input,
searches books and azkar in parallel, and shows both result groups.

### Migrations

- `exportSchema = true`; v1 and v2 JSON are committed under
  `data/schemas/com.sabbeh.data.local.SabbehDatabase/`.
- Release builds must never use destructive migration.
- Every future schema version needs a migration and a `MigrationTestHelper`
  test. `MigrationTest` verifies v1→v2 for both books and azkar, including the
  SQL defaults required by `ALTER TABLE ... ADD COLUMN ... NOT NULL`.

## Settings

`AppSettings` in `:core:model` contains validated settings: theme, zekr font
size, tashkeel visibility, default hide level, playback speed, ASR engine,
recording retention, notifications, and onboarding completion. `sanitized()`
clamps values (font size 18–40 sp, playback speed 0.5×–2.0×) and is covered by
unit tests. The reader settings sheet and the Settings screen edit the same
defaults.

`DataStoreSettingsRepository` maps Preferences keys to `AppSettings`. Unknown or
invalid enum values fall back to defaults; corrupt/unreadable DataStore files are
treated as empty preferences only for `IOException`. The mapper is unit-tested
without an Android context.

Scheduler thresholds and the full settings surface will be added with the
scheduler milestone. Language currently uses a small synchronous bootstrap
preference because the Activity must know its locale before the first frame; the
UI language switch in Settings writes that preference and recreates the
activity. A future migration can move language into DataStore while keeping the
bootstrap preference mirrored for startup.

## Arabic and RTL

- Default resources are Arabic; `values-en` provides English.
- `AppLocale` persists `ar`/`en` in a small SharedPreferences file.
- `MainActivity.attachBaseContext` applies the locale and layout direction before
  Compose starts, so an English-locale device still gets the Arabic default on
  first launch.
- AppCompat per-application locales are also set at startup, and the App Bundle
  language split is disabled because both locales are bundled.
- Material 3 and Compose derive layout direction from the configuration; rows,
  navigation, text alignment, and icons mirror automatically.
- IBM Plex Sans Arabic is used for UI copy and headings; Amiri is used for zekr
  text so longer passages stay comfortable to read. Amiri draws visually smaller
  at the same point size, which keeps zekr text close to the surrounding UI.
  Line heights allow for tashkeel.

## Testing

- `:core:model`, `:data`, and future pure modules: JUnit4 JVM tests.
- `:data`: Room in-memory instrumentation tests for CRUD, ordering, search, due
  queries, cascade deletion, and foreign-key enforcement.
- `:app`: Compose instrumentation tests for the navigation shell. RTL, Arabic/
  English switching, attached audio, media controls, repeat, and reader
  settings were smoke-tested manually on the emulator.
- `:domain` and `:core:arabic`: pure JVM tests for `RepeatController`,
  settings validation, Arabic display stripping, normalization,
  tokenization, alignment, scoring, grade boundaries, config validation, and
  seeded randomized matcher cases.
- `:core:arabic` has opt-in JaCoCo verification with a 90% branch limit; the
  current matcher result is 100% (199/199 branches). CI runs it with
  `-Pcoverage`. See [ARABIC_MATCHING.md](ARABIC_MATCHING.md#verification).
- Future: repository/ViewModel tests with coroutine test dispatchers, scheduler
  simulations, import/backup round-trips, and accessibility/RTL checks.

## Security and privacy boundaries

- `allowBackup=false` plus excludes for cloud backup and device transfer.
- Cleartext traffic disabled.
- `INTERNET`/`ACCESS_NETWORK_STATE` are used only for the ASR model download
  (pinned HTTPS URLs). Local ASR leaves speech on the device; the system
  recognizer fallback warns that it may use the network.
- Exported components: the launcher activity and the media `PlaybackService`
  (required for system media controls and future Android Auto). The service has
  no browse library yet and only exposes the active media session.
- Attached audio keeps a persistable SAF read grant and is never copied or
  uploaded.
- ASR and file parsing run off the main thread; microphone transcripts
  are never logged. The on-device benchmark writes transcripts only for
  developer-pushed public sample audio, inside app-private storage.
