# Audio playback

M3 adds offline audio to the reader. This document records the playback
contract, the privacy boundary, and the known limitations.

## Sources

Only **user-attached audio** is played: a recording selected through the Storage
Access Framework and stored as a persistable `content://` URI on the zekr.
There is no speech synthesis in the app.

Bundled books are read-only, so audio attachments are only offered for
user-created or imported books.

If no recording is attached, the reader says so and offers an attach action. If
an attached file can no longer be read, it reports the problem and offers to
remove the broken attachment. It never silently substitutes another source.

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

- Font size: 18–40 sp, persisted in settings.
- Tashkeel toggle: display-only stripping; the stored text is unchanged.
- Hide levels: show all, random 25/50/75%, hide all, or first-word hint. This is
  UI-only in M3 and deterministic for a given zekr/level; recitation scoring
  arrives in M6.
- Theme: system/light/dark, persisted in settings.
- The reader settings sheet and the Settings screen edit the same defaults.

## Verification

JVM tests cover the repeat state machine, Arabic display stripping, and
playback-speed validation. Manual emulator checks in M3 covered:

- attached WAV playback, media-session metadata, and notification permission;
- headset play/pause, two-pass repeat, speed 1.5×, and attachment persistence
  across process restart;
- font size, tashkeel stripping, hide/reveal, theme switching, pager navigation,
  and repeat-count reset between azkar.

The physical Mi 9T run is still blocked by MIUI's
`INSTALL_FAILED_USER_RESTRICTED`; see [DEVICE_SETUP.md](DEVICE_SETUP.md).

## Known limitations

- Playback requires an attached recording; zekrs without one cannot be played.
- There is no per-page auto-advance or continuous book queue yet.
- Notification artwork/metadata is basic; richer media metadata arrives with the
  library queue.
- Android Auto, voice search, and car-safe UI are deferred to M8.
