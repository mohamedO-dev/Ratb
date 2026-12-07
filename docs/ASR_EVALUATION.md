# ASR evaluation (M5–M6, updated 2026-12-06)

> **Current status (2026-12-06):** Nawah-ASR-60M is the only selectable
> on-device engine. Vosk remains in the codebase for rollback but is no longer
> selectable, and the Android system recognizer was removed. The experimental
> quran-asr-small model was integrated and removed the same day: it is
> Quran-only and collapses repeated phrases, so it cannot count azkar
> repetitions. The Whisper and quran-asr benchmark numbers below are kept as
> historical evidence and are not produced by the current app.

**Date:** 2026-11-21 (Nawah update 2026-11-23; Whisper removal 2026-11-27;
quran-asr experiment and removal 2026-12-06)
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
  `VoskFileTranscriber` in [`AsrBenchmarkTest.kt`](../app/src/androidTest/java/com/ratb/app/AsrBenchmarkTest.kt).
  The M6 Android JNI build now exists, but whisper.cpp still has no on-device
  or emulator benchmark; the numbers below are desktop CLI measurements.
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
| **Nawah-ASR-60M-Max-Arabic (desktop PyTorch, 2 threads)** | **8.3%** | **2.7%** | **87 ms** | **115 ms** | **0.017** | 728 MB¹ | 239 MB |
| **Nawah-ASR-60M ONNX (desktop, 2 threads)** | **8.3%** | **2.7%** | **69 ms** | **83 ms** | **0.01** | — | 68 MB |
| **Nawah-ASR-60M ONNX (x86_64 emulator, 3 threads)** | **8.3%** | **2.7%** | **164 ms** | **199 ms** | **0.03** | — | 68 MB |

¹ Whole-process PSS from `Debug.MemoryInfo` (`totalPss`), including the app's
Compose UI; the other entries are process peak RSS from `getrusage`. They are
not directly comparable, so the Nawah and whisper peaks are both RSS but still
include the Python/torch runtime, not an Android process. The ONNX rows report
no memory: `Debug.MemoryInfo` was only collected by the app-level benchmark.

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

### Nawah-ASR-60M (added 2026-11-21)

The user supplied the locally checked-out
[`oddadmix/Nawah-ASR-60M-Max-Arabic`](https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic)
checkpoint (239 MB fp32, 62.7M-parameter FastConformer + 2-layer LSTM predictor
+ additive TDT joiner, 128-mel kaldi fbank, 1024-unit BPE). It was run on the
same twelve WAVs with the model's own `parakeet_model.transcribe`, PyTorch 2.15
CPU, two threads, one model load for all utterances.

- **Accuracy:** 4 word errors out of 48 words (8.3% WER, 2.7% CER). Eleven of
  twelve ayahs are exact after app normalization; the remaining errors are
  `الا`/`الأبتر`-style hamza and spelling variants.
- **Speed:** 87 ms mean, 115 ms p95, RTF 0.017 — about 30× faster than whisper
  small beam 5 on the same host, and it is a transducer, so incremental decoding
  is possible instead of re-running a full encoder per partial.
- **Cost:** 239 MB download (larger than whisper small's 181 MB) and 62.7M
  parameters; the PyTorch RSS above is not an Android number.

This is the best measured option by a wide margin. The PyTorch checkpoint is
not shipped; the Android engine uses the upstream ONNX export instead.

### Nawah ONNX engine (added 2026-11-23)

The app now ships a Nawah engine (`AsrEngine.NAWAH`) backed by the official
[ONNX export](https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX):
`encoder.int8.onnx` (61.8 MB), `decoder.onnx` (8.4 MB), `joiner.onnx`
(1.6 MB), `config.json`, and `tokenizer_bpe1024.json` — 71.8 MB in total, all
pinned by SHA-256 in `AsrModelCatalog` and served as a five-file bundle.

- **Missing fbank graph.** The published export does not compute features
  ("they are not computed inside the graph"), so
  `data/src/main/assets/nawah/fbank.onnx` (344 KB) is bundled. It is a
  `torchaudio.compliance.kaldi.fbank` export (128 mel, 25/10 ms, povey, no
  dither, `snip_edges=false`) whose input is the waveform in `[-1, 1]`; the
  graph applies the model's ×32768 scale itself.
- **Decode.** Greedy TDT exactly as the model card describes: predictor starts
  on blank, argmax token and duration per step, `max(d, 1)` frames on blank,
  predictor step after a token, cap of 10 symbols on a zero-duration frame.
- **Desktop parity.** `tools/asr-bench/run_nawah_onnx.py` reproduces the
  PyTorch numbers through onnxruntime alone: 8.3% WER / 2.7% CER, 69 ms mean,
  RTF 0.01 on the same twelve WAVs.
- **On-device.** On the API 36 x86_64 emulator the Kotlin engine produced the
  same transcripts (8.3% / 2.7%), 164 ms mean / 199 ms p95, RTF 0.03. Both
  acceptance targets from the previous handover are met: WER equal to desktop
  and RTF far below 0.5.

Known limits:

- The model emits no tashkeel or punctuation; the app matcher is
  tashkeel-insensitive, so this only affects displayed partial text.
- Live partials re-decode the last 5 s of active speech every ~300 ms; the
  encoder is not fed incrementally yet. Partials are VAD-gated, a short
  utterance can reuse its last partial as the final, and utterances longer than
  20 s are decoded in overlapping chunks.
- The loader can prefer optional `.ort` or int8 decoder/joiner graphs when they
  are placed beside the pinned ONNX files, but no converted or quantized
  artifact is shipped or measured yet.
- The emulator is x86_64. `arm64-v8a`, `armeabi-v7a`, and `x86` ONNX Runtime
  libraries are packaged but only the x86_64 path has been run; the physical
  Mi 9T is still blocked by MIUI.
- Accuracy is measured on twelve short Quran clips. That is enough to choose an
  engine, not enough to certify recite grading across azkar vocabulary.
- The model card declares no license, and none appears in the Hugging Face
  repository metadata. The model is downloaded only on explicit user action and
  is never bundled, but redistribution remains a release-gate question.

### quran-asr-small (evaluated and removed 2026-12-06)

[`Abdou/quran-asr-small`](https://huggingface.co/Abdou/quran-asr-small) is a
33M-parameter Zipformer-CTC trained on Quran recitation. The app downloads an
int8 ONNX bundle (`model.int8.onnx`, 36.1 MB), its vocabulary (`tokens.txt`),
and the model's `spelling.json` word table — 36.2 MB in total. The model is
MIT-licensed, unlike Nawah.

- **Features.** The model expects 80-bin Kaldi fbank (25/10 ms Povey window, DC
  removal, pre-emphasis 0.97, 512-point FFT, 20–7600 Hz, `snip_edges=false`,
  samples in `[-1, 1]`). `QuranFbank` is a direct Kotlin port of the recipe in
  the model card, so the app does not need torch, sherpa-onnx, or a second
  native runtime. `QuranFbankTest` pins the output against the reference
  implementation.
- **Decode.** Greedy CTC over the 31-token vocabulary; repeats and the blank are
  dropped. The model emits Uthmani rasm without tashkeel (`العلمين`, `الانسن`);
  `spelling.json` rewrites those words to standard spelling (`العالمين`,
  `الإنسان`) before the app's matcher sees them.
- **Measured on the twelve bench clips.** 0.0% WER / 0.0% CER, 88.9 ms mean,
  RTF 0.017 on the desktop sherpa-onnx path. **This number is optimistic:** the
  clips are Mishary Alafasy, who is very likely in the model's EveryAyah
  training data. The model card's held-out numbers are 4.49% WER / 2.17% CER
  overall, 0.69% on unseen studio reciters, and 10.45% on phone recordings.
- **Scope.** Quran-only. It has not been benchmarked on azkar recordings; it
  will force non-Quran Arabic into Quranic spelling and is expected to be a poor
  fit for general azkar. Nawah remains the default for that reason.
- **App integration (removed).** It was wired as `AsrEngine.QURAN_ASR` with its
  own engine, model loader, Kotlin fbank, and `quran-asr-small-int8` catalog
  entry, in place of Vosk in Settings. It was removed together with the Android
  system recognizer on 2026-12-06 after testing found two blockers for Ratb's
  counters: a dhikr is outside its domain (TTS "سبحان الله" decoded as
  `صبحن لي`), and repeated phrases collapse to one occurrence (the same ayah
  twice decoded once, in both this app's decoder and the official sherpa-onnx
  runtime). Nawah remains the engine for azkar and counting.

## Decision

**Current default: Nawah-ASR-60M (`nawah-asr-60m-int8`).**

- Nawah scores 8.3% WER / 2.7% CER on the same twelve clips, with a 164 ms mean
  decode and RTF 0.03 on the API 36 x86_64 emulator. That is materially faster
  and more accurate than the historical Whisper small result (16.7% WER,
  2,826 ms mean).
- quran-asr-small was removed on 2026-12-06. It was accurate on single Quran
  clips but Quran-only and unable to report repeated phrases, so it could not
  drive Tasbih or azkar counting. Its numbers above remain as evaluation
  history.
- Vosk is no longer selectable. Its code, dependency, and catalog entries remain
  for rollback and for the existing Vosk benchmark harness; stored Vosk settings
  migrate to Nawah.
- The Android system recognizer was removed on 2026-12-06. It was opt-in
  because it could use the network; the app now ships only on-device
  recognition.
- Whisper and its three model entries were removed on 2026-11-27. Existing
  installs are migrated to Nawah on read, and the model repository deletes the
  old Whisper model directories.
- Nawah is still measured on twelve ayahs, not azkar, and arm64 phone latency is
  unmeasured. A wider accuracy run remains the next ASR validation step.

## Whisper removal (2026-11-27)

The `WHISPER` engine, the `WhisperSpeechRecognizerEngine`, the JNI wrapper, the
vendored `whisper.cpp` sources, and the three catalog entries
(`whisper-small-q5_1`, `whisper-base-q5_1`, `whisper-tiny-q5_1`) are gone. The
historical desktop benchmark numbers and `tools/asr-bench/run_whisper.py` are
kept only for reproducibility; they are not part of the shipped app.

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
- quran-asr-small's 0.0% bench result is not a generalization score: the bench
  reciter is likely in its training data. Its held-out phone-recording error is
  an order of magnitude higher. It had no azkar evaluation, and its inability
  to repeat phrases is why it was removed.
- The quran-asr fbank was a Kotlin port, not the reference sherpa-onnx
  implementation. It matched the reference off-device but never ran on arm64
  phone hardware before removal.
- WER is strict. Recite mode uses a tolerant word matcher, so a few errors are
  less damaging than the raw WER suggests; the ranking is still clear.
- Nawah has been measured on the x86_64 emulator but not on arm64 phone
  hardware; the Mi 9T still rejects installs, so real-device latency, memory,
  battery, and low-RAM behavior remain unverified.
- The historical whisper.cpp numbers were timed through its CLI, which paid
  process startup and model load per utterance; only `decodeMillis` was
  load-adjusted. They no longer describe the app.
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
python3 tools/asr-bench/run_nawah.py \
  --nawah-dir ~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic \
  --weights /tmp/nawah-bench/nawah_asr_60m_max_arabic.pt \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/nawah-60m.json
# Nawah ONNX bundle (onnxruntime + numpy + soundfile, no torch)
/tmp/nawah-bench/venv/bin/python tools/asr-bench/run_nawah_onnx.py \
  --onnx-dir /tmp/nawah \
  --fbank data/src/main/assets/nawah/fbank.onnx \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/nawah-onnx.json
# quran-asr-small (sherpa-onnx reference; same 80-bin fbank recipe as the app)
/tmp/quran-asr-venv/bin/python tools/asr-bench/run_quran_asr.py \
  --model /tmp/quran-asr/model.int8.onnx \
  --tokens /tmp/quran-asr/tokens.txt \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/quran-asr-small.json
python3 tools/asr-bench/score.py \
  --manifest tools/asr-bench/.samples/manifest.json \
  --results docs/asr-bench-results/*.json
ANDROID_SERIAL=emulator-5554 ./tools/asr-bench/run_android.sh
```

The on-device Nawah check is `NawahOnnxDeviceTest`; its push/install/instrument
commands are in the class KDoc. It writes `nawah-android.json` to the test
package's external files directory for `score.py`.

