# سبٍح (Sabbeh) — Azkar Memorization App — Implementation Plan

**Status:** Milestones 1–9 implemented; Whisper removed and Nawah is the default ASR engine (2026-11-27)
**Date:** 2026-11-21 (ASR update 2026-11-27)  
**App name:** **سبٍح / Sabbeh** (confirmed)

**ApplicationId:** `com.sabbeh.app` (can change until the first signed release)
**Platform:** Native Android, minSdk 26, compileSdk 37, targetSdk 37; Android Auto deferred
**Default UI language:** Arabic (RTL), English secondary  
**Offline-first:** yes — no accounts, no backend, no analytics

---

## TL;DR

- **App:** سبٍح / **Sabbeh** (`com.sabbeh.app`).
- Six Gradle modules, MVVM + Clean Architecture, pure `ArabicTextMatcher` and `ReviewScheduler`, Room + DataStore, Media3 + WorkManager, Hilt, Compose Material 3.
- Nine verified milestones; I stop after each and wait for your go-ahead.
- **Car reality:** a production Android Auto app here must be a media app. Browsing/playback/repeat/listen-and-repeat are in. In-car microphone capture, automatic grading, and a custom "start review" voice command are **not permitted** for a production build and are descoped. The phone remains the full experience.
- **Content reality:** حصن المسلم ships only after source/license verification and qualified review (candidate: MIT-licensed `asellam/HisnElMuslim`). Otherwise: importer + small sourced sample, and I tell you first.
- **ASR reality:** measured in `docs/ASR_EVALUATION.md`; Nawah-ASR-60M is the default, Vosk remains selectable but low-accuracy, and Whisper was removed. Models are downloaded, not bundled.
- **Decisions needed before release:** appoint a qualified content reviewer and choose the car approach when M8 is scheduled (see §16). Phone setup is in `docs/DEVICE_SETUP.md`.

---

## 0. How the work will be done

- Work in the 9 milestones defined in §14, in order.
- Each milestone ends with: build + unit tests + relevant UI tests + lint/detekt/ktlint + manual smoke test + docs updated + one git commit.
- I will stop after each milestone and post a short summary: what was built, what was verified, known limitations, and the next milestone. I will not start the next milestone until you say to continue.
- No production content will be invented or typed from memory. Bundled حصن المسلم text is gated on source/license verification and qualified review (see §12 and §16).
- Any requested feature that Android Auto policy does not allow for a production app will be descoped explicitly rather than worked around.

---

## 1. Scope

### In scope

- Books and azkar: CRUD, reorder, search, TXT/CSV/JSON import with preview and validation, JSON backup/restore.
- Bundled حصن المسلم book (subject to the content gate) with per-zekr attribution and an error-report action.
- Reader: large Arabic text, bundled Naskh-style font, tashkeel toggle, night mode, font size, listen mode (recorded audio or Arabic TTS), speed, repeat counter.
- Recite mode: on-device Arabic ASR, tolerant word-level matching, per-word feedback, score, concealment/hide levels.
- Near repetition (within-session/day) and far repetition (SM-2-style spaced repetition), configurable, with session queue, dashboard, streak, stats, notifications.
- Android Auto: safe, audio-first browsing and playback, plus a listen-and-repeat practice mode.
- Accessibility, privacy, offline operation, tests, documentation.

### Explicitly out of scope for v1

- Accounts, cloud sync, social features, analytics, crash reporting services.
- Tajweed analysis or judging pronunciation quality. Recitation is evaluated by **text match** between ASR output and the zekr text, not by acoustic Quranic recitation rules.
- Bundled recorded audio (licensing of audio is a separate problem). Recorded audio can be attached by the user; otherwise TTS is used.
- In-car microphone capture and in-car automatic grading (see §2 and §11).
- iOS/web/desktop apps.
- Multiple user profiles.

---

## 2. Feasibility decisions requiring your sign-off

| Requested | Decision | Reason |
|---|---|---|
| Android Auto review session where the app listens to the driver | **Not delivered as a listening feature.** Car mode is audio-first: browse, play, repeat, and a guided listen-and-repeat practice mode. No microphone capture in the car, no automatic scheduler update from car recitation. | A production Android Auto app of this kind must be a **media** app (`MediaBrowserService`/`MediaSession`). Templated media apps that could offer custom in-car interactions are still restricted to internal/closed testing tracks. A religious-memorization quiz is not a supported non-media car category, and recording/grading the driver is outside the permitted media experience. |
| In-car "excellent / try again" spoken grade | Not delivered. | Depends on in-car listening/grading, which is descoped above. Listening to a zekr in the car is practice, not assessment. |
| In-car speed control | Phone UI only; standard media controls in the car. | Playback speed is not a standard, consistently exposed Android Auto media control. |
| In-car "start review" voice command | Standard media voice actions only (search + play). A custom "start review" voice intent is not a supported media voice action. | Must stay within Gemini/Google Assistant media voice integration (`VC-1`). |
| Full حصن المسلم | Conditional on the content gate in §12. | Text must come from a verifiable dataset with a documented license and must be reviewed by a qualified person. If the gate fails, the app ships the importer plus a small, clearly-labelled, sourced sample, and I will tell you. |
| Default offline ASR | Nawah-ASR-60M (71.8 MB, 8.3% WER, RTF 0.03 on x86_64) is the default; Vosk remains optional and is labelled low-accuracy for Quranic recitation. Whisper was removed on 2026-11-27. | Keeps the APK small; the choice is evidence-based in `docs/ASR_EVALUATION.md`, not assumed. |
| Arabic TTS | Use the device's TTS engine, detect Arabic voice availability, and guide installation if missing. | TTS voices cannot be reliably bundled/licensed; offline Arabic TTS depends on the installed engine. Recorded audio remains the alternative. |

**Consequence:** the phone app is the complete product; the car app is a safe playback/practice companion. This is the maximum I can responsibly ship under current Android Auto policy.

---

## 3. Environment and toolchain

### Verified in this environment

- Android SDK at `~/Android/Sdk`; M1 installed platform **37.0** (Android 17), build-tools **37.0.0**, and the latest command-line tools. `compileSdk` and `targetSdk` are **37**; `minSdk` is 26.
- Emulator + `android-36.1` Google APIs Play Store system image installed; two AVDs present. M1 verification used `Medium_Phone_API_36.1`.
- No JDK on `PATH`; Android Studio JBR 21 is available at `/opt/android-studio/jbr`.
- No Gradle on `PATH`; network access to Google Maven/Maven Central/Gradle distributions works. M1 added the Gradle wrapper.
- `adb` works. The physical test device is a **Xiaomi Mi 9T (`davinci`), Android 11 / API 30, MIUI 12, arm64-v8a, 1080×2340, 6 GB RAM, ~52 GB free**; it was disconnected during M1 and again during M2, so M1/M2 device tests ran on the emulator. Android Auto 18.0 and Google TTS are installed on the phone. The Android Auto DHU extra is **not** installed yet (M8).
- API 30 / MIUI notes: no runtime `POST_NOTIFICATIONS` (Android 13+ only), but MIUI battery/autostart restrictions can delay WorkManager/ASR downloads; test with battery optimization disabled for Sabbeh. Arabic TTS voice data still needs to be confirmed in the TTS settings.
- Command-line tools are now installed at `~/Android/Sdk/cmdline-tools/latest`. The new `android sdk` CLI replaced the deprecated `sdkmanager` wrapper; M8 will install the DHU extra.

### Baseline versions (M1 verifies and pins them)

| Component | Baseline | Notes |
|---|---|---|
| JDK | 21 | Android Studio JBR; set `JAVA_HOME` in scripts/README |
| Gradle | 9.4.1 | Already cached; wrapper pinned |
| AGP | 9.2.0 | Built-in Kotlin; newer versions are available but are intentionally not adopted during M1 |
| Kotlin | 2.2.10 (KGP for pure JVM modules; AGP built-in for Android modules) | KSP `2.2.10-2.0.2`; `android.disallowKotlinSourceSets=false` is temporarily required |
| Compose | BOM 2026.09.00, Material 3 | Strict-mode tooling; Compose UI test 1.11.4 resolved by BOM |
| Hilt / KSP | 2.60.1 / 2.2.10-2.0.2 | KSP only, no kapt |
| Room | 2.8.5 | Schema export checked in; KSP |
| Media3 | 1.11.1 | ExoPlayer, MediaSession, MediaLibraryService (not wired in M1) |
| WorkManager | 2.12.0 | Reminders and scheduling refresh (not wired in M1) |
| DataStore | 1.3.0 | Preferences DataStore + typed settings mapping |
| Navigation Compose | 2.10.2 | String routes in M1; type-safe routes can follow |
| Vosk Android | 0.3.75 | ASR candidate (evaluation in M5) |
| Static analysis | detekt 1.23.8, ktlint plugin 14.2.0 | Zero findings gate; `.editorconfig` allows PascalCase `@Composable` functions |
| Tests | JUnit4, MockK 1.14.12, Turbine 1.2.1, coroutines-test 1.11.0, Room testing, Compose UI test, Espresso 3.7.0 | JUnit4 chosen for Compose test compatibility |

If AGP 9's built-in Kotlin or the latest Compose BOM creates a metadata/plugin conflict, M1 will pin the newest known-compatible combination and record the reason in `README.md`; the stack itself does not change.

---

## 4. Architecture

### 4.1 Shape

MVVM + Clean Architecture, unidirectional data flow:

```
Compose UI  →  ViewModel (StateFlow<UiState>, events)  →  Use cases
                                                        →  Repository interfaces
                                                        →  Data implementations
                                                           (Room, DataStore, SAF, ASR, audio)
```

- Domain and pure modules have **no Android dependencies**.
- Repositories expose `Flow` for observable data and `suspend` functions for writes.
- ViewModels expose one immutable `UiState` plus one-off effects via `Channel`.
- Room is the source of truth; import/backup operations are transactional.
- All ASR, model loading, file parsing, and TTS synthesis run off the main thread.

### 4.2 Gradle modules

| Module | Type | Contents |
|---|---|---|
| `:app` | Android application | Compose UI, navigation, Hilt entry points, MediaLibraryService/Auto, workers, onboarding |
| `:domain` | Pure Kotlin | Domain models, repository interfaces, use cases, queue/session orchestration interfaces |
| `:core:model` | Pure Kotlin | Shared domain value types used by domain, data, and scheduler |
| `:core:arabic` | Pure Kotlin | Arabic normalization, tashkeel stripping, `ArabicTextMatcher` |
| `:core:scheduler` | Pure Kotlin | `ReviewScheduler`, near/far state machine, session queue planner, day clock |
| `:data` | Android library | Room entities/DAOs/migrations, DataStore settings, importers, backup, repository implementations, ASR engines, TTS/audio implementations |

`:app` depends on everything; `:data` depends on `:domain`/`:core:model`; the pure modules depend on nothing Android. This keeps matcher and scheduler unit tests fast and enforces the dependency rule.

### 4.3 Key interfaces

- `SpeechRecognizerEngine` — start/stop/cancel/close + `Flow<AsrEvent>` (partial, final, confidence, amplitude, silence timeout, typed errors).
- `AudioResolver` / `ZekrPlayer` — resolves recorded audio or TTS cache; wraps ExoPlayer.
- `SettingsRepository` — typed settings flow + validated updates + reset.
- `BookRepository`, `ZekrRepository`, `ProgressRepository`, `StatsRepository`, `ReviewLogRepository`.
- `ContentImporter` / `BackupService` — safe, previewable, transactional.
- `Clock` and `Random` injected into scheduling/matching code for deterministic tests.

---

## 5. Data model and storage

### 5.1 Room schema (v2)

All IDs are UUID strings (stable across backup/restore). Timestamps are epoch milliseconds UTC. All child tables use foreign keys with `ON DELETE CASCADE` and indices.

**`books`**
`id` PK, `title`, `titleNormalized`, `author?`, `authorNormalized`, `description?`, `descriptionNormalized`, `language` (BCP-47), `sourceNote?`, `coverColor` (ARGB), `coverIcon`, `isBundled`, `bundledKey?` (stable, unique when non-null), `contentVersion`, `sortOrder`, `createdAt`, `updatedAt`.

**`azkar`**
`id` PK, `bookId` FK→books, `orderIndex`, `arabicText`, `arabicTextNormalized`, `translation?`, `translationNormalized`, `explanation?`, `sourceRef?`, `repeatCount` (default 1), `category?`, `categoryNormalized`, `audioUri?`, `audioDisplayName?`, `sourceKey?` (stable bundled identity), `createdAt`, `updatedAt`. Normalized fields are derived shadow columns for search.
Indices: `(bookId, orderIndex)`, `(bookId, sourceKey)` unique when `sourceKey` is non-null.

**`zekr_progress`**
`zekrId` PK/FK→azkar, `state` (`NEW`, `LEARNING`, `REVIEW`, `LAPSED`, `MASTERED`), `intervalDays`, `easeFactor`, `repetitions`, `lapses`, `learningStep`, `dueAt`, `lastReviewedAt`, `bestScore`, `totalReviews`, `createdAt`, `updatedAt`.
Indices: `state`, `dueAt`, `lastReviewedAt`.

**`review_logs`**
`id` PK, `zekrId` FK→azkar (cascade), `reviewedAt`, `mode` (`READ`, `LISTEN`, `RECITE`), `score?`, `grade?`, `transcript?` (only if the user opts in to history/backup), `durationMs`, `stateBefore`, `stateAfter`, `intervalAfter`, `easeAfter`, `lapsesAfter`.
Indices: `(zekrId, reviewedAt)`, `reviewedAt`.

**`daily_stats`**
`studyDate` (epoch day, PK), `newCount`, `reviewCount`, `minutes`, `avgScore`, `sessions`, computed/updated transactionally after reviews.

**Search implementation (M2 decision)**
- Uses normalized book title/author/description and azkar text/translation/category shadow columns plus escaped SQL `LIKE` queries.
- The expected bundled corpus is small, and a manually synchronized FTS table adds a second source of truth and awkward string-UUID mapping. FTS is deferred.
- Input is normalized with the same Arabic pipeline used to populate shadow columns; `%`, `_`, and `\` are escaped.
- The repository interface isolates search. If profiling later shows a need, add an FTS table in a migration without changing callers.
- No FTS table is part of the v2 Room schema.

### 5.2 Migrations and integrity

- Room schema exported to `schemas/` and committed.
- No destructive migration in release builds.
- v2 ships now with a v1→v2 migration and `MigrationTestHelper` coverage; every later version adds a migration + test.
- Import/backup/seed operations use a single Room transaction; no partial books.
- Reordering is validated in the domain; `(bookId, orderIndex)` is indexed but not unique to avoid SQLite reorder deadlocks.
- Bundled content updates match on `bundledKey` + `sourceKey`, preserve progress, and are offered to the user rather than applied silently.

### 5.3 Settings (DataStore)

Typed `AppSettings` flow with defaults, validation, and reset-to-defaults.

**M1 subset implemented:** theme mode, zekr font size, tashkeel visibility, default hide level, ASR engine id, recording retention, notification toggle, and onboarding completion. Values are clamped by `AppSettings.sanitized()` and covered by JVM tests.

**Target settings surface (added with each milestone):**

- Language (`ar` default, `en`, system), theme, font size, default tashkeel visibility, default hide level.
- ASR engine, selected model, model path/checksum, Wi-Fi-only download, save-recordings opt-in.
- Near steps, evening hour, per-session repeat count, new/day, review/day cap.
- Far intervals, ease start/min/max, mastered threshold, fuzz percent.
- Pass threshold, grade thresholds, day-start hour.
- Notification enabled/time, last prompt state.
- Onboarding complete, content version acknowledgements.

M1 language bootstrap is a small synchronous SharedPreferences value in `:app` because the Activity locale must be known before the first frame; the Settings switch uses it and recreates the Activity. Full DataStore-backed language selection can be added later while keeping the bootstrap mirror.

Complex structured settings are serialized as JSON strings inside Preferences DataStore and mapped/validated to a typed model; invalid values fall back to defaults with a recorded warning.

---

## 6. Arabic matching (`ArabicTextMatcher`)

Pure Kotlin, deterministic, configurable, well-tested.

### 6.1 Normalization pipeline

1. Unicode NFKC (expands presentation forms and ﷺ).
2. Remove tashkeel, Quranic annotation marks, superscript alef, and tatweel.
3. Unify alef variants (`أ إ آ ٱ` → `ا`), alef maqsura (`ى` → `ي`), ta marbuta (`ة` → `ه`, optional but on by default for ASR).
4. Normalize hamza forms (`ؤ`→`و`, `ئ`→`ي`; standalone `ء` optionally removed).
5. Normalize Arabic-Indic and Persian digits to ASCII.
6. Remove punctuation/symbols, collapse whitespace, trim.
7. Optional display-only tashkeel stripping is a **separate** function; it never unifies letters.

### 6.2 Alignment and scoring

- Tokenize expected and transcript text into words.
- Word-level Needleman–Wunsch alignment:
  - substitution cost = `1 - charSimilarity` (normalized Levenshtein ratio),
  - insert/delete cost = 1.0,
  - deterministic tie-breaking.
- Word status: `MATCHED` (similarity ≥ 0.85), `NEAR_MATCH` (≥ 0.60), `MISSED` (expected word, low similarity/absent), `EXTRA` (transcript word, low similarity/unmatched).
- Score: `100 × (matched + 0.7 × near) / expectedCount − min(10, 2 × extras)`, clamped to 0–100. Empty transcript → 0; empty expected text → 0 and not passed.
- `passed = score >= passThreshold` (default 85).
- Recall grade: `AGAIN < 60`, `HARD 60–79`, `GOOD 80–94`, `EASY 95+` (all configurable).
- Output includes expected/transcript words, per-word status + similarity + alignment index, counts, score, passed, and grade.

**Threshold note:** the default pass threshold (85) is stricter than the `GOOD` grade floor (80). A score of 82 is therefore `GOOD` for scheduling but not a "pass" in the UI. I will surface both honestly; review auto-advance keys off `passed`, scheduling keys off `grade`. If you prefer a single threshold, set both to 80 in settings — this is in the approval checklist.

### 6.3 Tests

Tashkeel-only differences, alef/ya/ta-marbuta/hamza variants, tatweel, Arabic-Indic digits, punctuation, repeated words, missing words, extra words, reordered words, empty transcript, empty expected text, partial recitation, long zekr, mixed Latin, FTS/search normalization parity, deterministic tie-breaking, score bounds, seeded randomized cases.

---

## 7. Review scheduler (`ReviewScheduler`)

Pure Kotlin, no Android, **no wall-clock calls** — `Clock`, time zone, and `Random` are injected.

### 7.1 State machine

`NEW → LEARNING ⇄ (near steps) → REVIEW ⇄ MASTERED`, with `AGAIN` moving a review to `LAPSED → LEARNING`.

### 7.2 Near repetition (التكرار القريب)

- Default steps: **1 min, 10 min, 1 h, same evening** (evening hour configurable, default 20:00).
- A new zekr is graded on first recitation:
  - `AGAIN`: stay at step 0, due +1 min, requeue within the session.
  - `HARD`: repeat the current step.
  - `GOOD`/`EASY`: advance one step.
- A zekr graduates to far repetition after completing all near steps with `GOOD` or better.
- In-session `AGAIN` items reappear after a configurable gap (default 4 other items).
- Per-session "repeat in a row" setting (default 3) controls repeated listening/recitation of the same card before moving on; it is separate from the graded steps.
- Same-evening due time: 20:00 of the current study day; if already past, due at `now + 2 h`, clamped to the end of the study day. Tests lock this behavior.
- `LAPSED` re-enters at step 0.

### 7.3 Far repetition (التكرار البعيد)

- SM-2-style fields: `intervalDays`, `easeFactor` (start 2.5, min 1.3, max 3.0), `repetitions`, `dueAt`, `lapses`.
- First intervals: 1, 3, 7, 14, 30, 60, 120 days, then `interval × ease`.
- Grade rules:
  - `AGAIN`: lapse, enter near repetition, `lapses++`, ease −0.20.
  - `HARD`: `interval × 1.2`, ease −0.15.
  - `GOOD`: next scheduled interval, ease unchanged.
  - `EASY`: `interval × 1.3`, ease +0.15.
- The first seven far intervals follow the default ramp; after that, the current interval is multiplied by ease. Grade multipliers apply on top of the ramp value.
- Interval fuzz: ±3% (configurable), never below 1 day, seeded `Random` in tests.
- `MASTERED` when interval ≥ 90 days (configurable); still reviewed.

### 7.4 Day, caps, session planning

- Study day starts at a configurable hour (default 03:00) in the device time zone; late-night reviews belong to the previous study day.
- Caps: new azkar/day (default 5), reviews/day (default 50), session repeat count. Lost caps roll over? **No** — caps apply per study day; the dashboard shows deferred counts.
- Session queue interleaves new/learning/due-far items, respects caps, reinserts `AGAIN` after a gap, and ends with a summary.
- Streak = consecutive study days with at least one completed review; dashboard shows it.
- Scheduling is transactional: progress update + review log + daily stats in one Room transaction.
- Notifications: daily reminder (WorkManager periodic) + next-due nudge (unique one-time work). WorkManager is inexact; near-step notifications may be delayed in Doze. The in-app session queue is the primary near-repetition mechanism. Documented.

### 7.5 Settings defaults

All from §7 plus pass/grade thresholds and reset-to-defaults. Validation rejects empty/unsorted step lists, intervals < 1 day, caps < 0, threshold outside 0–100.

### 7.6 Tests

- Multi-week simulations with all-GOOD, mixed, all-AGAIN, HARD-heavy, EASY-heavy patterns; assert each due date/interval/ease.
- Graduation, lapse/relearning, mastery, caps, queue interleaving, day-start boundary (02:59 vs 03:00), DST in `Africa/Cairo` and UTC, fuzz with seeded RNG, invalid settings.
- Deterministic virtual clock; no sleeps.

---

## 8. Speech recognition

### 8.1 Interface

`SpeechRecognizerEngine` with `start`, `stop`, `cancel`, `close`, and a `Flow<AsrEvent>`:

`Ready`, `Partial(text, confidence?)`, `Final(text, confidence?)`, `Amplitude(level)`, `SilenceTimeout`, `Error(PermissionDenied | ModelMissing | ModelCorrupt | EngineBusy | NoSpeech | Unavailable | Internal)`.

Engines are swappable and selected in settings.

### 8.2 Candidate engines

| Engine | Model / size | Strengths | Risks |
|---|---|---|---|
| Vosk (default candidate) | Arabic small `vosk-model-small-ar-0.3` ~100 MB; `vosk-model-ar-mgb2-0.4` ~318 MB | Streaming partials, mature Android library, Apache-2.0 | Classical dua/zekr vocabulary mismatch; memory on low-RAM phones |
| whisper.cpp | multilingual tiny/base, quantized (~40–150 MB) | Strong multilingual model, MIT | Heavier CPU, non-streaming, JNI build complexity, latency |
| Android `SpeechRecognizer` | system | No model download, optional on-device on API 31+ | May use network; privacy caveat; quality varies |

### 8.3 Evaluation and choice

- `tools/asr-bench/` script: WAV samples → both engines → WER/CER after the same Arabic normalization, real-time factor, p95 latency, peak memory, model size.
- Samples: public/open Arabic speech plus a small set of azkar recordings made with consent; no audio is committed. TTS-generated samples are a secondary smoke test only, not the decision basis.
- On-device measurement via an instrumentation benchmark on the emulator; physical-device measurement is recommended (none connected now).
- Decision + raw results + limitations documented in `docs/ASR_EVALUATION.md` before M6. Default engine and model are chosen there; the other remains selectable if viable.

### 8.4 Model manager

- In-app download with size displayed, Wi-Fi-only toggle, progress, pause/resume via HTTP Range + `If-Range`, SHA-256 verification, atomic unzip/rename, free-space check, cancel/delete, corruption recovery.
- Background download via WorkManager with a foreground notification where required; network is used **only** for model download.
- Vosk/Nawah native models are not bundled in the APK.
- Model is loaded off the main thread, reused across a session, and released after an idle timeout (default 5 min) and on app teardown.

### 8.5 Capture behavior

- `AudioRecord`, 16 kHz mono PCM16; amplitude flow for UI; energy-based VAD.
- Silence timeout after speech (default 1.5 s), max utterance length (default 90 s), cancel discards.
- Permission rationale + denied/permanently-denied handling; no recording saved by default. Opt-in recordings go to app-private storage, excluded from backup, with a delete-all action.

---

## 9. Audio and media session

> **Scope change (M6):** on-device TTS was removed from the product. The reader
> now plays user-attached recordings only; ignore the TTS steps and cache rules
> in this section. See `docs/AUDIO_PLAYBACK.md`.

- **Audio resolver:**
  1. user-attached local audio (SAF `content://` with persisted permission) → ExoPlayer;
  2. otherwise synthesize with Android TTS into a cache WAV (hash of text + voice) → ExoPlayer;
  3. if no Arabic TTS voice: clear error + "install/open TTS settings" action; recorded audio still works.
- **TTS cache:** LRU, 200 MB cap, clear-cache setting; synthesis progress/cancel; never blocks the main thread.
- **Repeat counts:** ExoPlayer repeats the current zekr internally (repeat-one) while a counter tracks progress; the exposed media queue is one item per zekr, so next/previous moves to the next zekr, not the next repetition. Recommended count comes from the zekr; user can override.
- **Speed:** 0.5×–2.0× via `PlaybackParameters`, persisted; phone UI.
- **MediaSession:** metadata (book + zekr title, index), playback state, custom extras for repeat progress. Audio focus and becoming-noisy handled by ExoPlayer/MediaSession.
- **MediaLibraryService (M8):** browse books/azkar, search/play from voice, standard transport controls. See §11.

---

## 10. UI / UX

### 10.1 Screens

| Screen | Key contents |
|---|---|
| Onboarding | Welcome; language/theme; notification explanation; TTS check; optional ASR model download with size; add حصن المسلم |
| Home / Today | New/learning/due counts, start session, streak, per-book progress bars, resume last zekr |
| Library | Books grid/list, search, add book, import |
| Book detail | Azkar list with progress badges, reorder, add/edit/delete, attribution, report error |
| Search | Across books/azkar; tashkeel-insensitive; result snippets |
| Zekr reader | Large text, pager, listen/recite tabs, font size, tashkeel toggle, hide level, repeat counter, speed, audio attachment, report error |
| Recite result | Score, pass indicator, colored per-word feedback (green/amber/red/gray), transcript, retry, reveal text |
| Review session | Queue progress, near/far badge, listen/recite, next/skip, session summary |
| Book/zaker editor | Validated form; reorder; audio picker; source/attribution fields |
| Import wizard | Choose file → preview & validation errors → confirm → result |
| Statistics | Daily reviews, minutes, average score, lapses, per-book mastery, streak |
| Settings | Language/theme/font, ASR model manager, scheduler + thresholds + reset, notifications, backup/restore, privacy, about/licenses |

### 10.2 Visual and Arabic design

- Material 3, custom palette (deep green/sand/gold), light/dark/system, high contrast.
- Bundled **IBM Plex Sans Arabic** (OFL) for UI copy and **Amiri** (OFL) for zekr text; licenses included; verified checksums.
- Full RTL: `supportsRtl`, Compose layout direction, mirrored directional icons, RTL-aware gestures and media controls.
- Arabic is the default in-app language. Strategy: English default resources + `values-ar`, with an in-app language preference applied via per-app locales (`AppCompatDelegate.setApplicationLocales`); first run defaults to Arabic regardless of system locale. Option: system/English.
- All user-visible strings in resources, including plurals (Arabic plural forms), dates, numbers, and accessibility strings. No hardcoded UI text.
- Tashkeel toggle affects display only; the matcher always normalizes.
- Hide levels: show all; hide random 25/50/75% with a stable per-session seed; hide all; first-word hint. Tap a hidden word to reveal; "reveal all" available. Accessibility semantics describe the concealment state.

### 10.3 Accessibility

- TalkBack labels/roles for every control; 48 dp minimum targets; logical RTL focus order.
- Per-word feedback announced as a summary ("8 matched, 1 missed, score 87") and not by color alone; icons/underlines supplement color.
- Live region for ASR partial/final result; announce session transitions.
- Supports font scaling to 200%; zekr font size independent 18–40 sp with generous line height for tashkeel.
- Contrast ≥ 4.5:1; no text baked into images; reduced-motion support.

---

## 11. Android Auto

### 11.1 Policy findings (to be expanded in `docs/ANDROID_AUTO.md`)

- Android Auto supports **media** apps built on `MediaBrowserService` + `MediaSession` (Media3 `MediaLibraryService`/`MediaSession` is the modern path). Media apps may be used while driving or parked.
- The Car App Library categories are navigation, POI, IOT, weather, media, messaging, and calling. There is no category for education/religious memorization.
- Templated media apps exist but are limited to internal/closed testing tracks (beta/EAP); they cannot be shipped broadly. They still require a MediaSession and media browser service.
- Driver-distraction and quality guidelines require short flows, no long text, standard media controls, and support for Gemini/Google Assistant media voice actions (`VC-1`).
- Therefore: no in-car quiz UI, no long zekr text on the car screen, no microphone capture/grading in the car.

### 11.2 Other car paths considered

| Path | What it would give us | Why it is not the v1 answer |
|---|---|---|
| **Classic Media3 media app** (chosen) | Browse, play, repeat, media voice commands, publishable | No mic capture or grading; this is the compliant production ceiling today |
| **Templated media app** (`CarAppService`, `androidx.car.app.category.MEDIA`, `MediaPlaybackTemplate`, CAL API 8+) | Custom playback actions, possibly a mic/voice action | Currently publishable only to **internal/closed testing** tracks (EAP/beta), not production. It must still remain a media app; a graded religious quiz risks rejection. Revisit if it reaches open/production tracks |
| **AAOS native app** (Android Automotive OS, not Android Auto projection) | A full "review while parked" experience with car mic, then switch to media-only while driving | Only runs on AAOS vehicles/emulators, not on Android Auto. Park-to-drive APIs exist but this is extra scope and hardware. Viable as an optional later module |
| **Games category** | Interactive quiz UI, but **parked only** | Games are supported on cars but must not be launchable/usable while driving; classing a religious education app as a game would violate the permitted-category rule (`PC-1`) and is not acceptable |
| **Phone mic while projected to Android Auto** | Record the driver on the phone | Driver distraction, no safe car UI, and not a permitted in-car media experience. Rejected |
| **Assistant custom voice action** | "Ask Sabbeh to start review" | Media apps only get media voice actions (search/play/pause/next); no API for continuous ASR or arbitrary transcripts in the car. Rejected |

**Conclusion:** for **Android Auto while driving**, there is no compliant way to do microphone-based recitation grading. The closest permitted experience is the audio-first practice mode in §11.3. If your car runs **AAOS**, or you want a **parked-only** review experience, that is a separate legitimate option — tell me and I will add it as an optional M10 (it does not replace the Android Auto restriction).

### 11.3 Delivered car experience

- Browse: Books → azkar, plus "Today" / "Continue" lists.
- Play: recorded audio or TTS, with repeat counts; next/previous; play/pause; standard media notification.
- Voice: search and play through standard media voice actions; voice "next/repeat" when the platform supports it.
- Listen-and-repeat practice: an audio-first track with a short spoken cue and repeated zekr, suitable for hands-free practice. Listening in the car does **not** count as a graded review; the scheduler is updated on the phone.
- A short, honest in-app notice explains that listening is practice, not assessment.

### 11.4 Implementation and testing

- `MediaLibraryService` + `MediaSession` + ExoPlayer; manifest metadata for Android Auto media.
- Browse tree builder and search are pure-testable; UI is rendered by the car.
- DHU setup documented in `README.md` + `docs/ANDROID_AUTO.md`: install the DHU SDK extra, enable developer mode, run the Desktop Head Unit, forward the ADB port, test with the Play Store emulator image.
- DHU test matrix: browse, play, pause, next/previous, repeat, search/voice, no-TTS error, app backgrounding, head unit reconnect.
- AAOS compatibility follows from the same media service; not a separate testing target in v1.

---

## 12. Bundled حصن المسلم content — gated

### 12.1 Candidate source (to verify in M2)

- **Primary candidate:** `asellam/HisnElMuslim` — JSON of the book (133 chapter entries; each zekr has text, recommended count, and a hadith reference), **MIT-licensed repository** (`LICENSE.md`), whose README states the text was transcribed from the printed book and cross-checked against another copy using Levenshtein comparison. Its chapter audio URLs are **not** bundled; audio licensing is not covered by the MIT text dataset.
- **Cross-check only:** other public Hisn al-Muslim JSON datasets (e.g. archived GitHub projects) may be used for textual diffing, but will **not** be bundled unless their license is acceptable. Cross-checking does not cure a licensing problem.
- The underlying book is a copyrighted work; the repository's MIT license covers the dataset/compilation. This nuance will be recorded explicitly in `docs/CONTENT_SOURCES.md`; the qualified reviewer and, if needed, a lawyer decide whether distribution is acceptable.

### 12.2 Gate before bundling

1. Pin the dataset commit + SHA-256 in `docs/CONTENT_SOURCES.md`.
2. Verify chapter/zekr counts, tashkeel, references, and recommended repeat counts.
3. Automated diff against a second source; manual spot-check of a defined sample by a qualified Arabic/Islamic reviewer.
4. Per-zekr attribution (`sourceRef`, book `sourceNote`) and an in-app "report an error in the text" action (copy/share/email with book, zekr ID, excerpt, app version; no automatic upload).
5. README + release checklist: **bundled text must be reviewed by a qualified person before release.**
6. If any gate fails: ship the importer plus a small, clearly-labelled, sourced sample (or no bundled text), and tell you before proceeding.

### 12.3 Import/seed pipeline

- Bundled JSON lives in assets with a manifest: content version, source URL, commit, license, SHA-256.
- Runtime import is transactional and idempotent; book is `isBundled=true`; progress preserved on updates via stable keys.
- A `tools/validate_content` script validates schema/encoding/duplicates before build.
- No content is typed from memory, ever.

### 12.4 Import formats and backup

- **TXT:** zekr blocks separated by blank lines or `---`; optional `@repeat=`, `@source=`, `@category=` lines; comments `#`; UTF-8 with/without BOM; CRLF support; block-numbered errors.
- **CSV:** header required (`arabic_text`, `translation`, `source_ref`, `repeat_count`, `category`, `audio_uri`); RFC 4180 quoting/newlines; UTF-8/BOM; Apache Commons CSV.
- **JSON:** versioned schema (`formatVersion`, `book`, `azkar[]`), documented in `docs/IMPORT_FORMATS.md` with a JSON Schema and sample; strict validation, field-level errors, no partial import.
- Limits and safety: file-size caps, encoding validation, duplicate/index checks, transactional insert, preview + confirm, no HTML execution, audio references restricted to content URIs / app-readable paths.
- **Backup:** versioned JSON with books, azkar, progress, and optional logs; stable IDs; merge or replace mode; preview; transactional restore; no audio bytes and no transcripts by default (privacy). Invalid audio references degrade gracefully. Restoring on a new device keeps text/progress but requires re-attaching audio.

---

## 13. Testing, quality, privacy

### 13.1 Test layers

- **Pure unit:** normalizer/matcher, scheduler/session planner, importers, backup serialization, settings validation, media queue logic, Auto browse/search.
- **Room:** in-memory DAO tests, FK/cascade tests, normalized Arabic search queries, migration tests with exported schemas.
- **Repository:** MockK + Turbine for flows; fake clock/random; import transactions.
- **ViewModel:** state/effect tests with coroutine test dispatcher.
- **Compose UI:** navigation, CRUD, import preview, reader controls, concealment, result semantics, settings reset, RTL; Hilt test application.
- **Manual:** emulator API 26/33/36, RTL, 200% font, TalkBack, dark mode, airplane mode, mic denial, no TTS voice, low storage, DHU (M8).
- **On-device ASR benchmark:** instrumentation + desktop WER script.

Targets: matcher and scheduler ≥ 90% branch coverage; no flaky time-dependent tests; all tests deterministic.

### 13.2 Quality gates

Every milestone:

```text
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest   # when UI/device tests are touched
./gradlew lintDebug detekt ktlintCheck
```

- Zero lint errors; detekt and ktlint clean; Kotlin compiler warnings treated as errors for our code where practical.
- Release build tested with R8 (keep rules for Room/Hilt/Media3/Vosk/whisper JNI).
- No TODO without a tracked note; no hardcoded UI strings; no debug logging of transcripts.
- Git: one commit per milestone with a descriptive message; docs included.

### 13.3 Privacy and offline

- No accounts, no analytics, no telemetry, no ads.
- Network only for ASR model download (and optional mail/share when the user chooses to report content). Cleartext traffic disabled; certificate validation default.
- Audio processed on-device, not uploaded. Not stored unless "save my recordings" is enabled; recordings live in app-private storage, are excluded from backup, and can be deleted in one action.
- Transcripts are stored only as part of an optional review log; backup excludes them by default.
- Permissions: `RECORD_AUDIO` (contextual), `POST_NOTIFICATIONS` (33+), `INTERNET`/`ACCESS_NETWORK_STATE` (model download), media playback foreground service permissions. No location/contacts/storage-wide permissions.
- Exported components limited to the media service required by Android Auto; everything else not exported.

---

## 14. Milestones

Each milestone is a verified increment; I will stop and summarize after each.

### M1 — Project setup, architecture, database, theme/RTL, navigation, seed pipeline
**Status: complete.** Implemented and verified on an API 36.1 emulator.

- Git init; Gradle wrapper; version catalog; six modules; Hilt; compiler/static-analysis config.
- Room v1 (all tables, FKs, indices; normalized-column search instead of FTS) + exported schema + in-memory tests.
- DataStore typed settings + defaults + tests.
- Theme (light/dark), Arabic fonts bundled (Noto Sans Arabic/Noto Naskh at the time; since 0.2.0, IBM Plex Sans Arabic for UI and Amiri for zekr text), full RTL, Arabic/English resources, language switching in Settings.
- Navigation shell with placeholder screens; onboarding flag in typed settings.
- Seed pipeline skeleton + content validation script and tests (no bundled text yet).
- README, architecture/content/device/third-party docs, CI workflow (build/unit/lint).
- **Verification notes:** build tools required platform 37.0 because current AndroidX artifacts compile against API 37; physical Mi 9T was disconnected, so instrumented tests and RTL smoke tests ran on `Medium_Phone_API_36.1`. Lint has only dependency-update/obsolete-v26-folder warnings; zero lint errors.
- **Exit:** debug APK launches on emulator; `assembleDebug`, unit tests, lint, detekt, ktlint pass; RTL smoke test; commit.

### M2 — Books/azkar CRUD, search, import, bundled حصن المسلم
**Status: complete.** Implemented and verified on an API 36.1 emulator; the
physical Mi 9T run remains pending because the device disconnected and MIUI
blocked the test APK with `INSTALL_FAILED_USER_RESTRICTED`.

- Library, book detail, editor, reorder, delete confirmations.
- Arabic-aware search over normalized book/zekr columns (`LIKE`; escaped
  wildcards; library debounce). Translation and category shadow columns were
  added before v2 was frozen.
- TXT/CSV/JSON import with preview/validation/confirm, transactional writes,
  file-size/repeat limits, and format documentation (`docs/IMPORT_FORMATS.md`).
- Room v2 migration for search columns, migration test, parser and import
  integration tests.
- Bundled content gate: source/commit/checksum/license recorded in
  `docs/CONTENT_MANIFEST.md`; a 3-zekr, clearly labelled, **debug-only** sample
  is seeded under a stable `bundledKey`; release builds contain no azkar text;
  attribution and report-error UI included.
- **Exit:** create/edit/reorder books and azkar; import all three formats incl.
  malformed files; search with/without tashkeel; labelled sample added with
  attribution; quality gates and commit.

### M3 — Reader, TTS/audio, repeat counter
**Status: complete.** Implemented and verified on an API 36.1 emulator; the
physical Mi 9T run remains pending because MIUI still rejects the test APK with
`INSTALL_FAILED_USER_RESTRICTED`.

- Reader pager, font size, tashkeel toggle, night mode, deterministic hide-level
  control (UI only), persistent defaults, and a reader settings sheet.
- Audio resolver with attached-audio precedence, on-device Arabic TTS with
  local-voice enforcement and a 200 MB cache, speed 0.5×–2.0×, repeat counter,
  and persistable SAF audio attachment.
- Media3 `MediaSessionService`/ExoPlayer, media notification, audio focus, and
  headset/notification play-pause.
- Pure JVM tests for `RepeatController`, `TtsCacheKey`, and Arabic display
  stripping; reader settings tests.
- **Verification notes:** emulator checks covered bundled TTS, attached WAV,
  two-pass repeat, 1.5× speed, notification/headset controls, hide/reveal,
  tashkeel stripping, theme switching, pager navigation, and attachment
  persistence after process restart. 37 JVM tests and 11 instrumentation tests
  pass; ktlint, detekt, lint, debug/release builds pass. Release APK contains no
  `assets/content/` azkar sample. Physical Mi 9T install remains blocked.
- **Exit:** offline playback of attached audio and TTS; repeat count honored;
  phone media controls work; commit.

### M4 — `ArabicTextMatcher`
**Status: complete.** Verified as a pure JVM module; no Android dependencies.

- Configurable normalizer pipeline (NFKC, tashkeel/marks/tatweel, digits, Arabic
  letter folding, punctuation, whitespace) with ta-marbuta and standalone-hamza
  options; default parity tested against Room search normalization.
- Source-indexed tokenizer, including NFKC ligature expansion such as `ﷺ`.
- Deterministic global word alignment using Needleman–Wunsch with normalized
  Levenshtein substitution costs; stable tie-breaking and low-similarity
  missed/extra row expansion for per-word feedback.
- Weighted score with near-match credit and capped extra-word penalties; pass
  threshold independent from `AGAIN/HARD/GOOD/EASY` grade mapping. Empty input
  and empty expected/transcript behavior are defined and tested.
- Validated `MatcherConfig` / `GradeThresholds`; shared `RecallGrade` from
  `:core:model`; no wall-clock, randomness, I/O, or Android API use.
- 44 `:core:arabic` tests (70 JVM tests total) cover normalization, tokenizer
  source mapping, similarity, all alignment statuses, score bounds, grade and
  config boundaries, search parity, ligatures, deterministic repeats, and
  seeded randomized cases. JaCoCo reports **199/199 branches (100%)**, above
  the 90% target; coverage tooling is opt-in with `-Pcoverage` so normal tests
  work offline. CI enforces it.
- Docs: [`docs/ARABIC_MATCHING.md`](docs/ARABIC_MATCHING.md).
- **Exit:** `:core:arabic` tests and coverage verification green; ktlint, detekt,
  lint, and debug/release builds green; no Android dependencies; commit.

### M5 — ASR interface, on-device engine, model manager, evaluation
**Status:** complete (2026-11-21).
- `SpeechRecognizerEngine` + events/errors; Vosk engine; whisper.cpp evaluation spike; Android SpeechRecognizer fallback.
- Model downloader with resume/checksum/progress/cancel; settings UI; permission + silence handling.
- Benchmark script + `docs/ASR_EVALUATION.md` with measured results and chosen default.
- **Exit:** transcribe Arabic test audio on emulator using downloaded model; resume/checksum tests; no network except download; commit.
- **Measured:** whisper.cpp small q5_1 16.7% WER / 5.9% CER; Vosk small 95.8% (97.9% on device), MGB-2 77.1%. M6 default is whisper.cpp small; Vosk remains selectable and labelled low-accuracy.

### M6 — Recite mode and per-word feedback
**Status:** complete (2026-11-21).
- whisper.cpp v1.9.5 vendored into `:data`; CMake/NDK CPU build for `arm64-v8a` and `x86_64`; JNI model load/decode and shared idle-unload cache.
- `AsrModelFormat` distinguishes Vosk ZIP trees from single-file GGML models; the installer verifies checksums, installs `<modelId>/model` or `<modelId>/model.bin`, and writes the manifest last.
- Default engine `WHISPER` / `whisper-small-q5_1`; Vosk and the system recognizer remain selectable. Settings filters the catalog by engine, switches models on engine change, and exposes recording retention.
- Recite screen: permission flow, partial/final transcript, amplitude, expected and transcript word feedback (matched/near/missed/extra), score/pass/grade, concealment/reveal, retry, and attempt save through `ReviewRepository` with `ReviewMode.RECITE` and no persisted transcript.
- Optional app-private WAV retention per completed attempt; retry/delete removes the previous file and canceled/failed sessions delete theirs.
- Pure `ArabicConcealment` and `RecitationFeedback` APIs shared with the reader; 188 JVM tests (0 failures) across the modules.
- **Exit:** recite a zekr with tashkeel/hamza variations; feedback correct; score/grade shown; retry; tests + commit.
- **Deferred verification:** on-phone whisper latency/memory and real microphone accuracy remain unmeasured until the Mi 9T accepts installs; emulator ASR benchmarking for whisper is also pending.

### M7 — Scheduler, dashboard, review session, notifications
**Status: complete (2026-11-21).**
- Pure `:core:scheduler` with near steps, same-evening due, SM-2 far repetition,
  lapse relearning, mastery, fuzz, study days, and a capped session planner;
  unit tests cover every branch class described in §7.6 (deterministic RNG).
- `ProgressRepositoryImpl`, transactional review + progress + daily-stat writes,
  and recitation results feeding the scheduler.
- Today dashboard, review session with four grades and summary, scheduler and
  reminder settings, daily WorkManager reminder with notification permission.
- **Exit:** scheduler/planner tests green; session interleaves and requeues;
  caps/day-start applied; debug APK builds. Notification delivery is verified by
  worker logic and settings, not by waiting for a real daily alarm.

### M8 — Android Auto
**Status: complete except DHU verification (2026-11-21).**
- `PlaybackService` is now a Media3 `MediaLibraryService` with a browsable
  books → azkar tree, playable attached recordings, and normalized Arabic media
  search built by the pure, unit-tested `AutoLibrary`.
- Auto media manifest metadata and `automotive_app_desc.xml` added;
  `docs/ANDROID_AUTO.md` records the policy findings, DHU steps, and limits
  (no in-car mic/grading, recorded audio only).
- **Open:** the DHU SDK extra is not installed, so the head-unit run has not
  happened. The service builds and the browse tree is tested on the JVM.
- `MediaLibraryService`/`MediaSession`/ExoPlayer; browse tree; playback/repeat/next/previous; media search/voice; listen-and-repeat practice track; manifest.
- `docs/ANDROID_AUTO.md` policy findings + DHU setup; DHU test run.
- **Exit:** DHU browse/play/next/voice search works; car restrictions documented; commit.

### M9 — Statistics, backup/restore, polish, accessibility, release docs
**Status: implemented 2026-11-21; device/DHU/accessibility runs remain.**
- Statistics screen: 30-day review/minute/score totals, streak, learning/mastered
  counts, recent days, and per-book progress from `daily_stats` and progress.
- Backup: versioned JSON of books, azkar, progress, review logs, and daily stats
  (no audio bytes) with merge or replace import, confirmation, and validation;
  `BackupCodec` has round-trip/version tests.
- Onboarding gate on first launch; settings are read before routing so returning
  users do not see it.
- R8/shrinking enabled for release with a JNI keep rule for the whisper bridge;
  `:app:assembleRelease` succeeds.
- [`docs/PRIVACY.md`](docs/PRIVACY.md) and
  [`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md) added; README updated.
- **Verified on the API 36.1 emulator (2026-11-23):** first-launch onboarding and
  persistence, statistics, backup export plus merge/replace import, the
  navigation smoke test, and an R8 release install/launch (test-signed).
- **Open:** no TalkBack/font-scale/rotation/airplane-mode run yet; reminder and
  whisper/recite hardware checks remain; release is unsigned; DHU verification
  from M8 carries over.

---

## 15. Risks and mitigations

| # | Risk | Impact | Mitigation / trigger |
|---|---|---|---|
| 1 | حصن المسلم license/accuracy | High — cannot ship text | Gate §12; documented source + checksum + qualified review; fallback to importer + sourced sample; tell you before release |
| 2 | Offline Arabic ASR accuracy/latency/RAM | High — core feature | Benchmark Vosk small/large + whisper.cpp; matcher tolerance; manual self-grade fallback; release model memory; document limitations |
| 3 | Android Auto policy restrictions | High — descoped features | Media-only approach; explicit limitation notice; validate with DHU and quality guidelines; no workarounds |
| 4 | Arabic TTS voice missing/offline | Medium | Detect + guide install; recorded audio; TTS cache; clear errors |
| 5 | AGP 9 built-in Kotlin / Compose / Hilt / KSP compatibility | Medium — build friction | M1 smoke gate; pin verified versions; fallback to AGP 9.5.1/Kotlin override; record decision |
| 6 | DHU not installed; physical device is an older MIUI/API 30 phone and MIUI blocks test APK installation | Medium — realism of ASR/Auto tests | Resolve MIUI `INSTALL_FAILED_USER_RESTRICTED` and keep the Mi 9T connected for real ASR/mic/TTS tests; install DHU in M8; add a modern emulator API 36 for behavior checks |
| 7 | Scheduler time/day-edge bugs | Medium | Pure module, injected clock, multi-week + DST/day-boundary tests |
| 8 | Room migrations/data loss | High | Exported schemas, migration tests, transactional imports, no destructive release migration |
| 9 | WorkManager timing for 1-min steps | Medium | In-app queue is primary; document notification delay; no exact-alarm hacks |
| 10 | TTS caching / Media3 repeat / Auto queue complexity | Medium | Prototype in M3; repeat-one + one-item-per-zekr design; fallback single-play |
| 11 | Arabic typography/tashkeel clipping/RTL | Medium | Bundled fonts, line-height, emulator + font-scale tests |
| 12 | Search FTS Arabic tokenization | Low/Medium | Normalized shadow text; FTS tests; LIKE fallback |
| 13 | Scope is very large | High | Milestones, strict gates, stop for approval; defer nonessential polish |
| 14 | Application ID not finalised | Low now, costly after signing | Use `com.sabbeh.app`; confirm before first release |
| 15 | Content updates break progress | Medium | Stable keys + content version + merge strategy + tests |

---

## 16. Approval checklist

Decided so far:

1. **App name:** **سبٍح / Sabbeh**. Proposed `applicationId`: `com.sabbeh.app`. Confirm the ID or send your preferred one; it should be unique on Play.
2. **Pass vs grade:** keep the spec defaults — pass **85**, grades **AGAIN <60 / HARD 60–79 / GOOD 80–94 / EASY 95+** — and make all of them configurable, with reset-to-defaults. No change needed.
3. **Testing device:** Xiaomi Mi 9T, Android 11 / API 30, 6 GB RAM — intermittently connected and currently blocked by MIUI `INSTALL_FAILED_USER_RESTRICTED` while locked; see `docs/DEVICE_SETUP.md`. M3 and M5 verification used the API 36.1 emulator. Real-device ASR/mic/TTS and Nawah arm64 latency tests still need a successful install before release.

Still needed before M5 / release:

4. **Car scope (deferred).** Phone work is approved; car work remains deferred. There is no compliant Android Auto way to do in-car mic capture/grading while driving (see §11.2). Choose one when M8 is scheduled:
   - **A (recommended):** ship the media + listen-and-repeat car experience now; phone remains the full product.
   - **B:** A plus an optional **AAOS-only parked review** module added as M10 (full review when parked, media-only while driving).
   - **C:** A plus an experimental **templated media** branch for closed testing only, not production.
5. **Content gate.** The source/commit/checksum/license are recorded, but qualified review is still pending. Who will do it? Until then, only the debug-only 3-zekr sample is present; release builds have no azkar text.
6. **ASR default.** Decided by the measurements in `docs/ASR_EVALUATION.md`: default to **Nawah-ASR-60M (71.8 MB download)**, with Vosk models optional and labelled low-accuracy for Quranic recitation. Nothing is bundled in the APK; download is Wi-Fi-only by default. Whisper was removed on 2026-11-27.
7. **Backup privacy.** JSON backup contains books/azkar/progress (+ optional logs) but **no audio files and no transcripts by default**. *(Recommended.)*
8. **Toolchain.** Approve AGP 9.2.0/built-in Kotlin baseline with a documented fallback if the M1 smoke build fails. *(Recommended.)*

M1–M6 are complete. M6 awaits review; reply with a go-ahead for M7 plus a decision on item 5 when content work is scheduled. Items 4 and 7–8 remain as previously agreed.

---

## 17. Definition of done for v1

- All in-scope features work offline on a mid-range device, with Arabic default and English available.
- Matcher and scheduler are pure, deterministic, and thoroughly tested.
- Books/azkar CRUD, all imports, search, bundled content (or documented fallback), reader, recite feedback, near/far scheduling, dashboard, notifications, stats, backup/restore, Android Auto media experience.
- Accessibility pass and RTL/Tashkeel/TTS checks completed.
- No analytics/network calls beyond model download; privacy behavior documented and enforced.
- Release build passes R8; `README.md`, `PLAN.md`, `docs/CONTENT_SOURCES.md`, `docs/ASR_EVALUATION.md`, `docs/ANDROID_AUTO.md`, `docs/IMPORT_FORMATS.md`, privacy/release checklists complete.
- **Release blocker:** bundled حصن المسلم text must carry documented provenance/license and a qualified reviewer sign-off.
