# Audio playback and TTS

M3 adds offline audio to the reader. This document records the playback
contract, the privacy boundary, and the known limitations.

## Source priority

1. **Attached audio** — a user-selected recording stored as a persistable SAF
   `content://` URI on the zekr. Attached audio always wins.
2. **On-device TTS** — generated from the zekr's Arabic text when no attachment
   exists. TTS output is cached as a WAV file in app-private cache storage.

Bundled books are read-only, so audio attachments are only offered for
user-created or imported books.

If an attached file can no longer be read, the reader reports the problem and
offers to remove the broken attachment. It does not silently fall back to a
different source.

## TTS policy

- Only installed **non-network Arabic voices** are accepted. If the device has
  no local Arabic voice, the reader shows an “install voice data” action instead
  of sending zekr text to a network voice.
- The feature uses the device's `TextToSpeech` engine. No TTS model is bundled
  with the APK, and the app does not declare the `INTERNET` permission.
- The cache key includes the spoken text, voice identity, Arabic locale, and a
  cache version. It is a SHA-256 hex string (see
  `domain/.../audio/TtsCacheKey.kt`).
- Cache files live under `cacheDir/tts`; the system may evict them. The cache is
  pruned after a successful synthesis once it exceeds **200 MB**, removing the
  least recently modified files first.
- Inputs longer than the platform's maximum TTS input length fail cleanly rather
  than being truncated.

## Playback

Playback uses Media3 ExoPlayer inside a `MediaSessionService`:

- ExoPlayer is configured for speech/media usage and audio focus.
- A `MediaSession` supplies the system media notification and external transport
  controls. Android 13+ requires `POST_NOTIFICATIONS` for the notification; the
  reader requests it on the first play action.
- The app declares the media-playback foreground-service permissions and keeps
  playback alive when the reader is backgrounded.
- Playback speed is stored in settings and clamped to **0.5×–2.0×**.
- The media queue currently contains the single zekr being practiced. Android
  Auto and a browsable library queue are deferred to M8.

### Repeat counter

`RepeatController` is pure JVM code with unit tests. It treats one full playback
completion as one pass:

- The target is at least 1 and defaults to the zekr's `repeatCount`.
- On each completion, the controller either requests a replay or finishes.
- A replay seeks to position zero and plays again; ExoPlayer repeat mode remains
  `REPEAT_MODE_OFF`.
- The reader allows a temporary per-session override (1–1000). The override is
  not written to the zekr; navigating to another zekr starts from that zekr's
  saved repeat count.
- Raising the target after the player has ended seeks back to zero on the next
  play action.

## Reader display controls

- Font size: 20–48 sp, persisted in settings.
- Tashkeel toggle: display-only stripping; the stored text is unchanged.
- Hide levels: show all, random 25/50/75%, hide all, or first-word hint. This is
  UI-only in M3 and deterministic for a given zekr/level; recitation scoring
  arrives in M6.
- Theme: system/light/dark, persisted in settings.
- The reader settings sheet and the Settings screen edit the same defaults.

## Verification

JVM tests cover the repeat state machine, TTS cache keys, Arabic display
stripping, and playback-speed validation. Manual emulator checks in M3 covered:

- bundled sample TTS playback and media-session metadata;
- notification permission, media notification, and headset play/pause;
- attached WAV playback, two-pass repeat, speed 1.5×, and attachment persistence
  across process restart;
- font size, tashkeel stripping, hide/reveal, theme switching, pager navigation,
  and repeat-count reset between azkar.

The physical Mi 9T run is still blocked by MIUI's
`INSTALL_FAILED_USER_RESTRICTED`; see [DEVICE_SETUP.md](DEVICE_SETUP.md).

## Known limitations

- TTS depends on the device's installed voice data; behavior varies by vendor.
- There is no per-page auto-advance or continuous book queue yet.
- Notification artwork/metadata is basic; richer media metadata arrives with the
  library queue.
- Android Auto, voice search, and car-safe UI are deferred to M8.
- The reader does not record audio or transcripts in M3.
