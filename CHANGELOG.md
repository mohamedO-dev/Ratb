# Changelog

All notable changes to رَطْب / Ratb are recorded here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html)
with a `0.x` line until the first store release. Versions are `0.x.y`; see
[`docs/VERSIONING.md`](docs/VERSIONING.md) for the `versionCode` formula and the
release steps.

## [0.4.0] - 2026-12-07

### Added

- Microphone picker under Settings → Speech recognition. It lists the phone's
  main mic plus any connected headset, labelled with the headset's own
  Bluetooth name ("soundcore Life U2i") rather than the generic or phone-model
  name some ROMs report. The choice is saved and resolved when a session starts,
  falling back to the system default if that device is gone.
- Bluetooth headsets are now routed through SCO for the duration of a session
  and released afterwards, so recognition records from the headset mic instead
  of silently continuing on the phone mic. On Android 12+ the picker asks for
  the nearby-devices permission it needs to read device names.
- Add-new-dhikr button in the Tasbih counter, with a dialog for custom text.
  Custom dhikr persist on the device, appear in the picker, and take part in
  voice counting.
- Live adhkar size preview in the font-size control, showing sample text at the
  selected size and the current sp value.
- ASR benchmark runner and results for quran-asr-small, with its evaluation
  notes in `docs/ASR_EVALUATION.md`.

### Changed

- The morning/evening hero now switches at Fajr and Asr, with the evening window
  running through the night, instead of splitting at Dhuhr and Maghrib; the
  separate night phase is gone.
- Zekr font-size steps are finer (18, 20, 22, 24, 26, 28, 30, 32, 36, 40 sp), so
  a tap changes the adhkar text by a modest amount instead of several points.
- The Tasbih microphone button scales and fades in when the counter screen opens.
- Nawah is the only selectable recognition engine. Vosk stays in the code for
  rollback, and stored Vosk settings migrate to Nawah.
- Multi-file models are described by a generic `ONNX_BUNDLE` format rather than a
  Nawah-specific one.

### Removed

- The Android system speech recognizer, including its manifest `<queries>` entry,
  settings copy, and network warning. Recognition is now on-device only.
- The playback-speed controls in the reader settings sheet and the Settings
  screen. The stored speed and playback path remain, so playback uses the saved
  value (1.0× by default).
- Model directories left behind by removed engines (Whisper, quran-asr-small) are
  now deleted on first launch.

## [0.3.0] - 2026-12-05

### Added

- First GitHub release with signed release APKs for each ABI, linked directly
  from the README.
- Release signing reads a gitignored `keystore.properties`; builds without it
  still produce an unsigned release.

### Changed

- Reordered the morning and evening adhkar (أذكار الصباح والمساء) to match the
  reference arrangement and added six adhkar to each. Existing zekr text and all
  existing cards are preserved.
- Renamed the project from **سبِّح / Sabbeh** to **رَطْب / Ratb**, including the
  application ID and package namespaces (`com.ratb.*`), launcher label, database
  name, build root project, benchmark scripts, and documentation.
- Replaced the distress/protection group icon with the new shield logo.

### Fixed

- Release builds no longer crash right after the Nawah model loads. R8 renamed
  `ai.onnxruntime.TensorInfo`, which ONNX Runtime resolves from JNI by name, so
  the first `OrtSession.run()` aborted the process. ONNX Runtime and Vosk
  classes are now kept from shrinking.

## [0.2.0] - 2026-11-29

### Changed

- **Typography.** Amiri (naskh) now renders azkar text and IBM Plex Sans Arabic
  renders the UI, replacing Noto Naskh Arabic and Noto Sans Arabic. Amiri sits
  visually smaller at the same size, so zekr text no longer dwarfs the rest of
  the screen. Both fonts ship under the SIL Open Font License, with the license
  texts in `app/src/main/assets/licenses/`.
- **Zekr text size.** The six sizes are now 18–40 sp with a 24 sp default
  (previously 20–48 sp, default 28 sp), and the app-wide scale moved to
  0.97×–1.08×. The size picker has clearly labelled smaller/larger controls.
  Stored 50 sp defaults migrate to the new default.
- **Tasbih counters.** Every dhikr keeps its own count instead of one shared
  count, so switching the selected dhikr shows that dhikr's own progress and
  reset clears only the selected dhikr. Counts start from zero each time the app
  opens and are no longer written to preferences; the target and selected dhikr
  still persist.

### Removed

- The persisted all-time Tasbih total and its summary row, along with the
  `tasbih_total` strings.
- The bundled Noto Naskh Arabic font, its license text, and the remaining Noto
  references in the docs.

## [0.1.0] - 2026-11-28

First internally versioned build: the nine implementation milestones plus the
Nawah ASR engine and the azkar redesign.

### Added

- Azkar home as a grouped two-column category grid over the bundled
  حصن المسلم content (132 categories, 309 azkar), with per-zekr repeat counts,
  hadith references, haptic counting, and continuous voice counting that shares
  counters with manual taps.
- Tasbih tab with a large tap circle, dhikr selector, 33/99/100/1000/free
  targets, and voice counting; replaces the former Stats tab.
- Reader pager with font size, tashkeel toggle, hide levels, night mode, and
  offline audio playback through Media3 (0.5×–2.0×, media notification, headset
  controls).
- Recite mode with word-level feedback, score, grade, and review scheduling,
  backed by a deterministic Arabic matcher.
- On-device Nawah-ASR-60M (ONNX) as the default engine, with Vosk and the opt-in
  system recognizer still selectable; on-demand, SHA-256-verified model
  downloads.
- Daily review reminders through WorkManager, JSON backup/restore, statistics,
  onboarding, and Android Auto browse/playback as a media app.
- App-wide font scale, Arabic/English resources, and RTL layout throughout.
- Split per-ABI debug APKs to keep shared builds small.

### Changed

- Whisper was removed entirely; Nawah is the shipped default engine and stored
  Whisper preferences migrate to it.

[Unreleased]: https://github.com/mohamedO-dev/Ratb/compare/v0.4.0...HEAD
[0.4.0]: https://github.com/mohamedO-dev/Ratb/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/mohamedO-dev/Ratb/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/mohamedO-dev/Ratb/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/mohamedO-dev/Ratb/releases/tag/v0.1.0
