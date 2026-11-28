# Privacy

Sabbeh is offline-first. It has no accounts, analytics, ads, or network
telemetry.

## Data on the device

- **Library:** books and azkar you import, create, or receive as bundled
  content, stored in the local Room database.
- **Progress:** review state, intervals, due dates, daily counts, and review logs.
  Review logs store the score and duration, not the recognized transcript.
- **Audio:** files you attach stay where you picked them (the app stores only the
  URI and display name). Playback reads that URI locally.
- **Settings:** language, theme, reader defaults, scheduler values, and reminder
  time in DataStore.

## Microphone

Recitation checks use the microphone only after you start a recording. Audio is
processed on-device by the recognizer (the Nawah ONNX graphs or Vosk) and is
not written to storage or sent anywhere. The partial/result transcript is compared with the zekr
text to compute a score and is discarded; only that score is saved.

## Network

The app does not upload data. A network request happens only when you explicitly
download an optional ASR model from its documented URL (and the GitHub release
check if you use that flow); the download is a plain HTTPS fetch of model files.

## Backup files

Settings → Backup exports a JSON file via the system file picker. It contains
book text, azkar text, progress, review logs, daily statistics, and audio URI
strings — not audio bytes. Treat the file as personal data; the app does not
upload it. Restoring merges or replaces local data, as you choose.

## Removing data

Clearing app storage or uninstalling removes the database and settings. Exported
backup files remain wherever you saved them until you delete them. Attached audio
files are not deleted by the app.

## Children

The app has no user-generated public content, accounts, or ads.
