# Handover — Sabbeh after M9

**Date:** 2026-11-23
**Branch:** `main`
**Last committed milestone:** M8 (`482343b`, Android Auto media app); M9
(statistics, backup/restore, onboarding, R8, privacy/release docs) is complete
in the working tree and committed in this session.

## Where the project is

Milestones M1–M9 are implemented. The app builds in debug and R8-minified
release, and the JVM test, lint, detekt, and ktlint gates are green. On
2026-11-23 the M9 flows were exercised on the `Medium_Phone_API_36.1` AVD
(API 36); no physical device was connected and the DHU is not installed.

### M9 deliverables

- **Statistics** — `StatsViewModel`/`StatsScreen` show 30-day review, minute, and
  average-score totals, the current streak, learning/mastered counts, recent
  days, and per-book mastery.
- **Backup/restore** — `BackupCodec` (versioned JSON) plus
  `BackupRepositoryImpl`; books, azkar, progress, review logs, and daily stats
  are exported. Import validates references and duplicates, then merges or
  replaces transactionally. Audio bytes are never included.
- **Onboarding** — first launch routes to `OnboardingScreen`; settings are read
  before the NavHost is composed, so returning users do not see a flash. The
  gate is persisted in `AppSettings.onboardingCompleted`.
- **Release** — R8/shrinking enabled with a JNI keep rule for
  `com.sabbeh.data.asr.whisper.WhisperNative`; the release APK builds.
- **Docs** — `docs/PRIVACY.md`, `docs/RELEASE_CHECKLIST.md`, README/PLAN
  updated.

### Known gaps in M9

- "Merge" upserts whole daily-stat rows; it does not add counts to existing rows.
- The streak is computed inside the 30-day stats window, so it is capped at 30
  in the UI.
- No TalkBack, 200% font-scale, rotation, or airplane-mode pass has been run.
- Release signing is not configured; `:app:assembleRelease` produces an unsigned
  APK. `versionCode`/`versionName` are still `1`/`0.1.0`.

## Verification run in this session

```bash
export JAVA_HOME=/opt/android-studio/jbr
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew test ktlintCheck detekt lintDebug :app:assembleDebug   # pass
./gradlew :app:assembleRelease                                   # pass (unsigned)
./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest  # pass
```

Emulator (API 36.1) results:

- All 10 `:data` instrumentation tests pass, including Room migration and import.
- Both `:app` tests pass; the ASR benchmark is skipped unless its model and
  samples are provisioned.
- `SabbehNavigationTest` was fixed for the new onboarding gate: it now waits for
  settings to load, taps **Get started** when onboarding appears, and then walks
  Today → Library → Stats → Settings → Today.
- Manual: clearing app data shows onboarding; **Get started** reaches Today and
  onboarding does not reappear after force-stop/restart. Statistics renders the
  30-day empty state and the debug book's 0/3 progress.
- Manual backup round-trip: exported `sabbeh-backup.json` (3.67 kB, format
  version 1) through the SAF picker; imported it once with **Merge** and once
  with **Replace**. Both reported 4 items, and Stats still showed one book with
  three azkar (no duplicates, cascade delete survived replace).
- Release smoke: the R8 APK was signed with the local debug key only for testing,
  installed, and launched on a cleared data set; onboarding appeared and the
  crash buffer stayed empty. The real release still needs its own signing config.

Not run: physical Mi 9T, DHU, TalkBack, 200% font scale, rotation, airplane
mode, reminder delivery, or the whisper/recite hardware check.

## Remaining work (in priority order)

1. **Remaining validation**: whisper/recite stop behavior and model download on
   the emulator, reminder delivery, font scale 200%, TalkBack, rotation,
   airplane mode, plus the physical Mi 9T check (MIUI still blocks installs
   while locked). The M9 onboarding/stats/backup paths already passed on the
   API 36.1 emulator.
2. **Release readiness**: choose a signing setup outside the repo, bump
   `versionCode`/`versionName`, confirm `com.sabbeh.app`, run
   `docs/RELEASE_CHECKLIST.md` end to end.
3. **Android Auto (M8) DHU run** — the SDK extra is still not installed, so the
   browse/play/voice-search test is pending.
4. **Content gate** — bundled حصن المسلم text still needs a documented source,
   checksum, and qualified review; release builds intentionally contain no azkar.
5. **Optional Nawah-ASR-60M on-device engine** (from the previous handover).
   Desktop accuracy is 8.3% WER / 2.7% CER at RTF 0.017 on 12 clips. The
   checkpoint at `~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic`
   (`nawah_asr_60m_max_arabic.pt`, SHA-256
   `0a2a98beb49973845cf86a1dbad0f2170a3ac77c707d4a4a45beedc818483bbb`) must be
   exported encoder/decoder/joiner → ONNX, decoded with NeMo-TDT greedy rules
   through `onnxruntime-android`, and fed 128-mel kaldi fbank features. Keep
   whisper small as the fallback; stream partials every ~400 ms; never log
   transcripts. Acceptance: WER within ~2 points of desktop and RTF < 0.5 on the
   API 36 emulator.
6. **GitHub** — no remote is configured and `gh` is not installed. Add the
   remote and push when available; `freebuff-chat-*.md` is already gitignored.

## Copy-paste prompt for the next session

> Continue the Sabbeh Android app (`~/Documents/code/azkar_app`). M1–M9 are
> implemented and committed; all JVM tests, ktlint, detekt, lint, debug, and
> unsigned release builds pass as of 2026-11-23. Next: validate M6–M9 on a
> device/emulator (recite + stop, backup round-trip, onboarding persistence,
> reminder, TalkBack, 200% font, airplane mode) and run
> `docs/RELEASE_CHECKLIST.md`. Then configure release signing and bump the
> version, run the Android Auto DHU check if the SDK extra can be installed, and
> only after that consider the optional Nawah-ASR ONNX engine described in
> `HANDOVER.md`. Do not log transcripts. Report what could not be run.
