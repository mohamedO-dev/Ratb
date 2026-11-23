# Release checklist

## Build and quality gates

- [ ] `./gradlew test` (all modules) is green.
- [ ] `./gradlew :app:assembleDebug` succeeds.
- [ ] `./gradlew :app:lintDebug detekt ktlintCheck` is clean.
- [ ] `./gradlew :app:assembleRelease` succeeds with R8, and the APK/AAB installs
      and launches without a `ClassNotFoundException`/`NoSuchMethodError`.
- [ ] `versionCode` bumped and `versionName` set in `app/build.gradle.kts`.
- [ ] Release signing configured outside the repo (keystore + `signingConfigs`);
      the checked-in build produces an unsigned release build.
- [ ] Application ID `com.sabbeh.app` confirmed; it cannot change after publish.

## Functional smoke test (device or emulator)

- [ ] First launch shows onboarding; **Get started** opens Today and does not
      reappear after restart.
- [ ] Import a book, edit a zekr, attach audio, play with repeat.
- [ ] Review session: manual grading and a recite check update the schedule;
      Today reflects due items and the streak.
- [ ] Statistics: 30-day counts and per-book progress match the data.
- [ ] Backup: export, wipe app data, import → library, progress, and stats
      restored; audio URIs show the "re-link" behavior, not a crash.
- [ ] Reminder at the configured hour; tapping opens the app.
- [ ] Rotate, change font scale to 200%, and run TalkBack through Today, Library,
      Settings, and the reader.

## Android Auto

- [ ] DHU installed; browse root → book → zekr; play/pause/next/previous work.
- [ ] Media voice search returns recorded azkar and starts playback.
- [ ] Unrecorded azkar are visible but not playable (no synthesizer).
- [ ] Phone playback and the media notification still work after the service
      change.

## Content and policy

- [ ] Bundled content has a documented source, checksum, and qualified review
      (see `CONTENT_MANIFEST.md`); do not ship unreviewed حصن المسلم text.
- [ ] Third-party notices in `THIRD_PARTY.md` cover fonts, models, and libraries.
- [ ] `PRIVACY.md` and the store privacy form agree: no analytics, no uploads,
      microphone used only for on-device recitation checks.
- [ ] Android Auto screenshots/description mention media playback only (no
      in-car grading).

## Store assets

- [ ] Icon, feature graphic, phone screenshots (Arabic + English).
- [ ] Short/full description; "works offline" claim verified in airplane mode.
- [ ] Data safety section: no data collected/shared, files and audio handled
      on-device.
- [ ] Closed testing track run with the Auto declaration if the Auto listing is
      included.
