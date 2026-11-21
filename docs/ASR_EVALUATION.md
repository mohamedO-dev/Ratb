# ASR evaluation (M5)

**Date:** 2026-11-21
**Decision deadline:** before M6 (recite mode)
**Raw results:** [`asr-bench-results/`](asr-bench-results/)
**Tooling:** [`tools/asr-bench/`](../tools/asr-bench/README.md)

## Question

Which on-device Arabic recognizer should power recite mode: Vosk (small Arabic
or MGB-2), whisper.cpp (quantized tiny/base/small), or the Android system
recognizer? The choice must be based on measured accuracy, latency, and memory,
not on model availability.

## Method

- **Samples:** twelve short public Quran recitations (Mishary Alafasy, via
  `everyayah.com`), 2.5–12.5 s each, 61.8 s of audio in total. Reference text is
  the Uthmani ayah from `api.alquran.cloud`. Audio is fetched on demand and is
  not committed. See [`tools/asr-bench/samples.json`](../tools/asr-bench/samples.json).
- **Why Quran recitation:** recite mode currently targets azkar and short
  memorized passages. A reciter with tajweed is closer to that use than read
  broadcast-news speech. The sample set is still a proxy: no azkar recordings
  with consent were available, so these numbers are indicative.
- **Preprocessing:** every sample is 16 kHz mono PCM16 WAV.
- **Scoring:** corpus WER and CER after the app's normalization
  (`ArabicNormalizer`, search/default options: NFKC, tashkeel/Quranic-mark
  removal, alef/ya/ta-marbuta folding, punctuation removal). This is the text
  recite mode will actually match, not a generic newspaper metric. WER is
  strict word-level edit distance; an empty transcript counts every reference
  word as a deletion.
- **Vosk:** model loaded once and reused (matching `VoskModelCache`), one
  recognizer per utterance. Python `vosk` 0.3.45, models
  `vosk-model-small-ar-0.3` (287 MB installed) and
  `vosk-model-ar-mgb2-0.4` (666 MB installed).
- **whisper.cpp:** v1.9.5 `whisper-cli`, language `ar`, 8 threads, beam 5 unless
  noted. Each utterance is a separate process, so wall time includes model load;
  `decodeMillis` subtracts a measured silence-run load cost. Models are the
  official quantized GGML files (`ggml-*-q5_1.bin`).
- **Host:** 13th Gen Intel Core i5-13450HX, 16 threads, 15 GB RAM, Linux
  (x86_64). These are desktop numbers and are not phone latency.
- **On-device:** Android 16 / API 36 x86_64 emulator, 1080×2400. Vosk small was
  installed by the app's own downloader/installer and transcribed through
  `VoskFileTranscriber` in [`AsrBenchmarkTest.kt`](../app/src/androidTest/java/com/sabbeh/app/AsrBenchmarkTest.kt).
  whisper.cpp has no Android build yet, so it was not measured on device.
- **Physical phone:** the Xiaomi Mi 9T still rejects `adb install` with MIUI
  `INSTALL_FAILED_USER_RESTRICTED` and was locked, so it could not run this
  milestone's tests.

## Results

| Engine / model | WER | CER | Mean decode | p95 decode | RTF | Peak RSS | Model size |
|---|---|---|---|---|---|---|---|
| Vosk small Arabic 0.3 (Android emulator) | 97.9% | 97.8% | 1317 ms | 1506 ms | 0.26 | 627 MB¹ | 287 MB |
| Vosk Arabic MGB-2 0.4 | 77.1% | 58.9% | 3399 ms | 3750 ms | 0.66 | 739 MB | 666 MB |
| Vosk small Arabic 0.3 (desktop) | 95.8% | 88.6% | 895 ms | 1096 ms | 0.17 | 574 MB | 287 MB |
| whisper.cpp base q5_1 | 56.2% | 18.9% | 1243 ms | 1327 ms | 0.24 | 199 MB | 57 MB |
| whisper.cpp small q5_1, greedy | 25.0% | 8.1% | 2611 ms | 2654 ms | 0.51 | 350 MB | 181 MB |
| **whisper.cpp small q5_1, beam 5** | **16.7%** | **5.9%** | 2826 ms | 3026 ms | 0.55 | 467 MB | 181 MB |
| whisper.cpp tiny q5_1 | 64.6% | 32.4% | 592 ms | 773 ms | 0.12 | 133 MB | 31 MB |

¹ Whole-process PSS from `Debug.MemoryInfo` (`totalPss`), including the app's
Compose UI; the other entries are process peak RSS from `getrusage`. They are
not directly comparable.

### What the numbers look like in practice

- Vosk small returns an empty transcript for most utterances and stray words
  for the rest (`"طيب"`, `"أنا رجل"`, `"يعني"`), on both desktop and device.
  This is not a harness bug: the files decode, the durations are right, and the
  same empty output appears in both environments.
- Vosk MGB-2 hears fragments (`"الحمدوني لا هي العالمين"` for
  `"الحمد لله رب العالمين"`) but misses entire utterances. MGB-2 is trained on
  broadcast news, which explains part of the mismatch, but it is still not
  usable for matching.
- whisper.cpp small beam 5 is close to correct on 9 of 12 ayahs and never
  returns empty text, for example:
  - `"الحمد لله رب العالمين"` (exact after normalization)
  - `"إلا الذين آمنوا وعملوا الصالحات وتواصوا بالحق وتواصوا بالصبر"` (exact)
  - `"ومن شر غاسق إذا وقب"` (exact)
  - `"إن شانئك هو الأبطر"` (one word: الأبتر → الأبطر)
  - `"إلهي الناس"` (one word: إله → إلهي)
- whisper.cpp tiny and base are fast and small but garble enough words that
  per-word feedback would often mark a correct recitation as wrong.

## Decision

**Default engine for M6: whisper.cpp with `ggml-small-q5_1.bin`.**

- It is the only measured configuration with usable accuracy on this sample set
  (16.7% WER, 5.9% CER). The matcher tolerates some near-misses, but a 56–96%
  WER engine would make recite feedback meaningless.
- 181 MB is a reasonable one-time download and is smaller than the 287 MB Vosk
  small install. It is not bundled in the APK.
- Greedy decoding is ~8% faster but raises WER from 16.7% to 25.0%; keep beam 5
  as the default and expose a speed preference only if M6 profiling shows it is
  needed on low-end devices.
- Vosk remains selectable as a low-memory option, but Settings labels it as
  low-accuracy for Quranic recitation. It is not a fallback for grading.
- The Android system recognizer remains the no-download fallback. It may use the
  network on some devices (the UI warns about this), so it is opt-in and never
  selected automatically when a local model exists.
- whisper.cpp integration (NDK/CMake, JNI, model catalog entry, idle unload) is
  **M6 work**. Until it lands, the M5 mic-test screen keeps using Vosk, and the
  persisted default stays `VOSK` so the app does not select an unavailable
  engine. Flip the default to `WHISPER` in the same change that adds the engine.

Pinned whisper.cpp model checksums for the M6 catalog:

| Model | Bytes | SHA-256 |
|---|---|---|
| `ggml-small-q5_1.bin` | 190,085,487 | `ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb` |
| `ggml-base-q5_1.bin` | 59,707,625 | `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898` |
| `ggml-tiny-q5_1.bin` | 32,152,673 | `818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7` |

The app-side Vosk catalog checksums were also verified against the downloaded
archives:

| Model | SHA-256 |
|---|---|
| `vosk-model-small-ar-0.3.zip` | `8696c91f39ec67a08c513845cfac26dbd4e81937be4fba25233e6c5435c18ca9` |
| `vosk-model-ar-mgb2-0.4.zip` | `357469ae1bb4d7a3810c9cd6b86d33bc135898dfc134e6df8bc2ddd28c5fe77a` |

## Limitations

- Twelve short ayahs from one reciter are not a substitute for the azkar corpus
  or for multiple speakers. The decision should be re-checked with consented
  azkar recordings before release; the tooling is ready for that.
- WER is strict. Recite mode uses a tolerant word matcher, so a few errors are
  less damaging than the raw WER suggests; the ranking is still clear.
- Desktop whisper.cpp numbers do not predict phone latency. M6 must measure RTF,
  memory, and battery on the Mi 9T (or a comparable device) before choosing the
  default thread count and whether small is viable on low-RAM phones.
- whisper.cpp was timed through its CLI, which pays process startup and model
  load per utterance; only `decodeMillis` is load-adjusted.
- Emulator decode time varies with host load: a clean rerun measured 739 ms
  mean / 0.14 RTF for Vosk small, while the recorded run measured 1317 ms /
  0.26. Accuracy was stable at 97.9% WER. Treat the on-device latency as an
  order of magnitude, not a precise phone number.
- Android SpeechRecognizer quality and on-device/network behavior were not
  measured. API 30 devices generally lack guaranteed offline recognition, so it
  stays a fallback.
- The emulator used a slow NAT path for the 100 MB Vosk download; one attempt hit
  the 30 s read timeout and the next resumed from 48 KB and finished. That
  exercises the resume path, but it is not a throughput benchmark.

## Reproducing

```bash
python3 tools/asr-bench/fetch_samples.py --out tools/asr-bench/.samples
# desktop runners; see tools/asr-bench/README.md for model paths
python3 tools/asr-bench/score.py \
  --manifest tools/asr-bench/.samples/manifest.json \
  --results docs/asr-bench-results/*.json
ANDROID_SERIAL=emulator-5554 ./tools/asr-bench/run_android.sh
```
