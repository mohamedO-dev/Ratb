# Android Auto

Sabbeh is a **media** app on Android Auto. It cannot record, grade, or display
long zekr text on the car screen.

## Policy summary

- Android Auto supports media apps built on `MediaBrowserService` /
  `MediaLibraryService` plus a `MediaSession`. Media apps may be used while
  driving or parked.
- There is no Car App Library category for education or religious practice, and
  templated media apps are currently limited to internal/closed testing tracks.
- Driver-distraction rules require short flows, standard transport controls, and
  no reading tasks. Microphone-based recitation grading in the car is not a
  permitted experience, so it is not attempted.
- Voice actions are the platform's media search/play actions (VC-1); the app
  does not define a custom voice intent.

## What ships

`PlaybackService` is a Media3 `MediaLibraryService` with an ExoPlayer session:

- **Browse:** root → books → azkar. Books are folders; azkar are items.
- **Play:** a zekr with an attached recording plays with the standard play/pause,
  next/previous, and repeat controls. The phone's repeat counter still applies to
  the active item.
- **Search:** media voice search matches normalized Arabic text and book titles;
  only recorded azkar are returned because there is no speech synthesis.
- **No grading:** listening in the car is practice, not an assessment. The
  scheduler is only updated from the phone.
- Unrecorded azkar remain browsable but are marked not playable, so the car UI
  does not try to start silence.

The browse tree is built by `domain/.../auto/AutoLibrary.kt`, which is pure JVM
code with unit tests for folders, playability, and tashkeel-insensitive search.

## Manifest

```xml
<service android:name=".audio.PlaybackService" android:exported="true"
    android:foregroundServiceType="mediaPlayback">
    <intent-filter>
        <action android:name="androidx.media3.session.MediaLibraryService" />
        <action android:name="android.media.browse.MediaBrowserService" />
    </intent-filter>
</service>
<meta-data android:name="com.google.android.gms.car.application"
    android:resource="@xml/automotive_app_desc" />
```

`res/xml/automotive_app_desc.xml` declares `<uses name="media" />`.

## Desktop Head Unit (DHU)

1. In Android Studio SDK Manager install **Android Auto Desktop Head Unit
   Emulator**.
2. On the phone/emulator, enable Developer options → **Android Auto** →
   *Developer mode* → **Start head unit server**.
3. Forward the port: `adb forward tcp:5277 tcp:5277`.
4. Run the DHU:
   `~/Android/Sdk/extras/google/auto/desktop-head-unit`.
5. Browse Sabbeh, play a recorded zekr, test play/pause/next/previous and media
   voice search.

**Status:** the DHU SDK extra is not installed on this workstation, so the
head-unit flow has not been exercised. The service compiles, the browse tree is
unit-tested, and the phone playback path is unchanged; the DHU run remains an
open verification item (see `PLAN.md` M8).

## Known limitations

- No in-car microphone capture or grading (policy and safety).
- No listen-and-repeat audio track without a user-attached recording.
- No richer artwork/metadata; items show the zekr text (truncated) and book title.
- AAOS follows from the same media service but is not a separate test target.
