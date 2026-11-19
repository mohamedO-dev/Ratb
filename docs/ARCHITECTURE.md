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

M1 contains the module boundaries, domain models, repository contracts, Room
schema, settings mapping, and the navigation shell. Use cases and repository
implementations arrive with CRUD in M2.

## Room v1

All IDs are strings (UUIDs) so they survive JSON backup/restore. Time values are
stored as UTC epoch milliseconds; daily study dates are local epoch days.

| Table | Purpose | Important constraints |
|---|---|---|
| `books` | User and bundled books | `bundledKey` unique when non-null |
| `azkar` | Individual azkar | FK `bookId → books.id` cascade; `(bookId, orderIndex)` index; `(bookId, sourceKey)` unique when source key is non-null |
| `zekr_progress` | Scheduler state per zekr | FK `zekrId → azkar.id` cascade; due/state indices |
| `review_logs` | Attempt history | FK `zekrId → azkar.id` cascade; recent/review-time indices |
| `daily_stats` | Aggregates per local study day | Epoch-day primary key |

`azkar.arabicTextNormalized` is a derived, hidden shadow column used for
tashkeel-insensitive search. It will be filled by the Arabic normalization
pipeline when CRUD/import is implemented.

### Search decision

The plan originally proposed FTS4 tables. M1 ships normalized columns plus
`LIKE` queries in the DAOs instead:

- The expected bundled dataset is small (hundreds to a few thousand azkar).
- String UUID primary keys make Room's content-backed FTS mapping awkward, and a
  manually synchronized FTS table adds a second source of truth.
- The repository interface isolates search, so an FTS table can be introduced in
  a later migration if measurements justify it.

Queries must normalize the user query with the same pipeline used to populate
`arabicTextNormalized` and must escape SQL `LIKE` wildcards. This is implemented
with the search/CRUD work in M2.

### Migrations

- `exportSchema = true`; the v1 JSON is committed under
  `data/schemas/com.sabbeh.data.local.SabbehDatabase/1.json`.
- Release builds must never use destructive migration.
- Every future schema version needs a migration and a `MigrationTestHelper`
  test.

## Settings

`AppSettings` in `:core:model` contains validated M1 settings: theme, zekr font
size, tashkeel visibility, default hide level, ASR engine, recording retention,
notifications, and onboarding completion. `sanitized()` clamps values and is
covered by unit tests.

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
- Amiri is used for display text; Noto Naskh Arabic is used for UI copy. Both are
  bundled and line heights allow for tashkeel.

## Testing

- `:core:model`, `:data`, and future pure modules: JUnit4 JVM tests.
- `:data`: Room in-memory instrumentation tests for CRUD, ordering, search, due
  queries, cascade deletion, and foreign-key enforcement.
- `:app`: Compose instrumentation test for the navigation shell. RTL layout and\n  Arabic/English switching were also smoke-tested manually on the emulator.
- Future: repository/ViewModel tests with coroutine test dispatchers, matcher
  and scheduler simulations, import/backup round-trips, and accessibility/RTL
  checks.

## Security and privacy boundaries

- `allowBackup=false` plus excludes for cloud backup and device transfer.
- Cleartext traffic disabled.
- No network permission in M1. It will be limited to model download later.
- The only exported component now is the launcher activity. Future media/Auto
  components will be exported explicitly and only where required.
- ASR, TTS, and file parsing will run off the main thread; transcripts are never
  logged.
