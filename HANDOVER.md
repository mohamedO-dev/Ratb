# Handover — Ratb after M9 and the Nawah ONNX engine

> **Historical snapshot.** This document describes the working tree as it stood
> on 2026-11-27. The Nawah engine, the azkar redesign, and the typography and
> Tasbih changes have since been committed, and the app is at version **0.2.0**
> (see [`CHANGELOG.md`](CHANGELOG.md) and
> [`docs/VERSIONING.md`](docs/VERSIONING.md)). Treat the open-items list below as
> a record of what was outstanding then, not as current status.

> **2026-11-27 update:** Whisper was removed from the app (engine, native build,
> catalog entries, and UI). Nawah-ASR-60M is the shipped default; Vosk and the
> system recognizer remain selectable. The historical Whisper notes below are
> kept for context only.

**Date:** 2026-11-25 (Whisper removal 2026-11-27)
**Branch:** `main`
**Last committed milestone:** v0.5.0. The Nawah-ASR ONNX engine plus the
navigation/recite/Azkar/Tasbih changes described below are released.

## Latest changes (2026-11-25)

- **Bundled book.** The full Hisn al-Muslim text (132 chapters, 322 azkar) is in
  `data/src/main/assets/content/`, generated from the MIT `asellam/HisnElMuslim`
  dataset by `tools/build_hisn_bundle.py`, and seeded at startup as a read-only
  book. `rn0x/Adhkar-json` was considered but has no license. Provenance and
  checksums are in `docs/CONTENT_MANIFEST.md`; the text is still unreviewed and
  the release content gate is unresolved.
- **Azkar.** Home is now a grouped two-column category grid (icon, title, count)
  with thematic headings for morning/evening, sleep/waking, prayer, food, travel,
  illness, protection, daily life, and nature. A category opens
  `AzkarCategoryScreen`, which shows each zekr in full with its repeat count and
  hadith reference; tapping a card counts repetitions and confirms each one with
  a short vibration plus a tick sound; the target completion gets a double
  vibration and double tick (`ui/common/CountFeedback.kt`).
- **Azkar voice mode.** `AzkarCategoryScreen` has a fixed bottom-center mic
  toggle. It listens continuously, scoring every zekr that still needs
  repetitions on each live decode, so reciting a zekr from the middle of the
  list moves the target card (and the word highlight) to it. Recognised words
  accumulate across pauses; a pass counts the repetition (vibration and tick)
  and advances. Like the tasbih counter, a repetition is
  counted from the live partial decode, one per utterance, so the card can
  complete before the silence endpoint; the final transcript is used only when
  no partial counted it. Counters live in the ViewModel and
  `SavedStateHandle`, shared by manual taps and voice; transcripts stay in
  memory only.
- **Tasbih.** Replaces the Stats tab. Large tap circle, dhikr chips, targets
  33/99/100/1000/free, reset, persisted count/total/target/phrase in private
  shared preferences, and vibration per tap (`VIBRATE` permission added). It
  also has the shared fixed bottom-center mic: every final transcript is matched
  against the Arabic dhikr list, the best phrase is selected automatically, and a
  passing match counts one repetition with the same vibration and tick as a tap.
- **Stats UI removed** (`ui/stats`, destination, strings, nav-test tag); daily
  stats and review data still feed backup and the database.

## Where the project is

Milestones M1–M9 are implemented. The optional Nawah-ASR-60M on-device engine
from the previous handover is now integrated and measured:

- `AsrEngine.NAWAH` is the default in Settings alongside Vosk and the system
  recognizer. Whisper was removed on 2026-11-27.
- The published ONNX export (encoder.int8, decoder, joiner) is downloaded as a
  five-file bundle with per-file SHA-256 and a staged install. The 344 KB Kaldi
  fbank graph is bundled in the APK because the export has none.
- Greedy TDT decode, 16 kHz-only contract, idle unload, and partial decodes
  every ~300 ms over the last 5 s while speech is active. A 1.5 s silence
  endpoint, partial-as-final reuse, and 20 s chunking keep short dhikr snappy.

### Verification run in this session

```bash
export JAVA_HOME=/opt/android-studio/jbr
export PATH="$JAVA_HOME/bin:$PATH"    ./gradlew test ktlintCheck detekt lintDebug :app:assembleDebug :app:assembleRelease
# pass; 246 JVM tests, 0 failures

./gradlew :data:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.ratb.data.asr.nawah.NawahOnnxDeviceTest
# pass on Medium_Phone_API_36.1 (API 36, x86_64)
```

Nawah measurements (same twelve clips as `docs/ASR_EVALUATION.md`):

| Run | WER | CER | Mean decode | p95 | RTF |
|---|---|---|---|---|---|
| Desktop ONNX, 2 threads | 8.3% | 2.7% | 69 ms | 83 ms | 0.01 |
| API 36 x86_64 emulator, 3 threads | 8.3% | 2.7% | 164 ms | 199 ms | 0.03 |

Both acceptance targets from the previous handover are met: WER equal to the
PyTorch desktop result and RTF far below 0.5. The checksums in
`AsrModelCatalog` were verified against the Hugging Face API, and both APK
variants (debug and R8 release) package `assets/nawah/fbank.onnx` and the
`libonnxruntime*.so` files.

Artefacts: `docs/asr-bench-results/nawah-onnx.{json,md}`,
`docs/asr-bench-results/nawah-android.{json,md}`, desktop runner
`tools/asr-bench/run_nawah_onnx.py`, device check `NawahOnnxDeviceTest`.

### UI changes in this session

- Removed the **اليوم / Today** tab and the review-session screen, route, view
  models, strings, and navigation test references. The scheduler, planner, and
  progress/review writes stay in the data layer so review can be re-added.
- Added **الأذكار / Azkar** as the start destination: all zekr grouped by their
  `category` field, with a fixed order for morning/evening/sleep/waking/prayer/
  ablution/food/travel/illness, other categories alphabetical, uncategorized
  last, and hamza/tashkeel-insensitive grouping. Tapping opens the reader.
- Recite mode colors the zekr text itself (green correct, amber near with
  underline, red missed/wrong) and no longer renders the live or final
  transcript box.
- Whisper was fully removed on 2026-11-27. Its JNI/CMake build, vendored
  `whisper.cpp`, catalog entries, settings enum value, strings, and tests are
  gone; stored Whisper preferences migrate to Nawah and old model files are
  deleted on startup.

### Known gaps

- Nawah accuracy is measured on twelve short ayahs, not azkar vocabulary.
- The emulator is x86_64. `arm64-v8a` runs are unmeasured and the physical Mi 9T
  still rejects installs with MIUI `INSTALL_FAILED_USER_RESTRICTED`.
- The Nawah model card declares no license; it is downloaded on demand and never
  bundled, but redistribution is a release-gate question (see
  `docs/THIRD_PARTY.md`).
- Partial transcripts re-decode the last 5 s; the encoder is not incremental.
  Optional `.ort`/quantized graphs are supported by the loader but no converted
  artifact is shipped or measured yet.
- M9 gaps are unchanged: "merge" upserts whole daily-stat rows, the streak is
  capped at the 30-day window, no TalkBack/font-scale/rotation/airplane pass,
  and release signing is absent. Version numbers were `1`/`0.1.0` at the time of
  writing and are now `200`/`0.2.0`.
- `app-release-unsigned.apk` grows to ~230 MB because ONNX Runtime ships four
  ABIs; a Play App Bundle would split them. Not addressed here.

## Remaining work (in priority order)

1. **Commit the Nawah engine** — done in `0f69733`; kept here as history.
2. **ASR validation.** Nawah is now the default (71.8 MB, 8.3% WER, RTF 0.03 on
   x86_64). It still needs a wider azkar accuracy run and an arm64 latency
   measurement. Next candidate: the Apache-2.0 Nawah-ASR-118M-v5 (speech-LLM,
   needs ONNX + quantization).
3. **Remaining M6–M9 validation** on a device: recognition/recite stop behavior,
   reminder delivery, TalkBack, 200% font scale, rotation, airplane mode, and the
   physical Mi 9T check.
4. **Release readiness**: signing outside the repo, `versionCode`/`versionName`,
   confirm `com.ratb.app`, run `docs/RELEASE_CHECKLIST.md`, license review for
   Nawah.
5. **Android Auto (M8) DHU run** — the SDK extra is still not installed.
6. **Content gate** — bundled حصن المسلم text still needs documented source,
   checksum, and qualified review; release builds intentionally contain no azkar.
7. **GitHub** — no remote is configured and `gh` is not installed.

## Copy-paste prompt for the next session

> Continue the Ratb Android app (`~/Documents/code/azkar_app`). M1–M9 are
> committed; the Nawah-ASR ONNX engine is finished in the working tree
> (`AsrEngine.NAWAH`, bundle downloads, greedy TDT, tests, benchmark results in
> `docs/asr-bench-results/nawah-*`, tests/ktlint/detekt/lint/debug/release all
> green, 8.3% WER / 0.03 RTF on x86_64). Whisper has since been fully removed
> and Nawah is the default; validate Nawah on a wider azkar set and on arm64,
> then continue the remaining device validation
> (`docs/RELEASE_CHECKLIST.md`, TalkBack, 200% font, rotation, airplane mode,
> reminder delivery, Android Auto DHU). Never log transcripts. Report what could
> not be run.
