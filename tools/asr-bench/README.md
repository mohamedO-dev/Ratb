# ASR benchmark

Measures Arabic word/character error rates, decode latency, real-time factor,
and peak memory for the engines considered in M5. Audio is fetched on demand and
is never committed.

Results and the model decision live in
[`docs/ASR_EVALUATION.md`](../../docs/ASR_EVALUATION.md).

## Samples

`samples.json` lists twelve short public Quran recitations (Alafasy, via
`everyayah.com`) with their Uthmani reference text. They are a stand-in for the
azkar this app will recognize: same language, mostly short utterances, but not
dua-specific vocabulary.

```bash
python3 tools/asr-bench/fetch_samples.py --out tools/asr-bench/.samples
```

This downloads the MP3s with `curl`/`urllib`, converts them to 16 kHz mono PCM16
WAV with `ffmpeg`, and writes `manifest.json`. `.samples/` and `.results/` are
ignored by git.

## Desktop runners

```bash
# Vosk (loads the model once, like the app)
python3 -m venv .venv && .venv/bin/pip install vosk
.venv/bin/python tools/asr-bench/run_vosk.py \
  --manifest tools/asr-bench/.samples/manifest.json \
  --model /path/to/vosk-model-small-ar-0.3 \
  --out tools/asr-bench/.results/vosk-desktop.json

# Nawah-ASR-60M (PyTorch desktop; model code not vendored)
python3 -m venv /tmp/nawah-bench/venv
/tmp/nawah-bench/venv/bin/pip install torch torchaudio --index-url https://download.pytorch.org/whl/cpu
/tmp/nawah-bench/venv/bin/pip install tokenizers soundfile
/tmp/nawah-bench/venv/bin/python tools/asr-bench/run_nawah.py \
  --nawah-dir ~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic \
  --weights /path/to/nawah_asr_60m_max_arabic.pt \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/nawah-60m.json

# Nawah-ASR-60M ONNX bundle (onnxruntime only, no torch)
curl -LO https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main/encoder.int8.onnx
curl -LO https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main/decoder.onnx
curl -LO https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main/joiner.onnx
curl -LO https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main/config.json
curl -LO https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX/resolve/main/tokenizer_bpe1024.json
# move the five files into /tmp/nawah, then:
.venv/bin/python tools/asr-bench/run_nawah_onnx.py \
  --onnx-dir /tmp/nawah \
  --fbank data/src/main/assets/nawah/fbank.onnx \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/nawah-onnx.json
# The runner prefers encoder.int8.ort, decoder.ort / decoder.int8.onnx, and
# joiner.ort / joiner.int8.onnx when those files are present, matching the app.

# quran-asr-small (sherpa-onnx reference; the app uses its own Kotlin fbank)
python3 -m venv /tmp/quran-asr-venv
/tmp/quran-asr-venv/bin/pip install sherpa-onnx soundfile numpy
curl -L -o /tmp/quran-asr/model.int8.onnx \
  https://huggingface.co/Abdou/quran-asr-small/resolve/main/model.int8.onnx
curl -L -o /tmp/quran-asr/tokens.txt \
  https://huggingface.co/Abdou/quran-asr-small/resolve/main/tokens.txt
/tmp/quran-asr-venv/bin/python tools/asr-bench/run_quran_asr.py \
  --model /tmp/quran-asr/model.int8.onnx \
  --tokens /tmp/quran-asr/tokens.txt \
  --samples tools/asr-bench/.samples \
  --out docs/asr-bench-results/quran-asr-small.json

# whisper.cpp (one CLI process per sample; subtracts measured model load)
git clone --depth 1 https://github.com/ggml-org/whisper.cpp /tmp/whisper.cpp
cmake -S /tmp/whisper.cpp -B /tmp/whisper.cpp/build -DCMAKE_BUILD_TYPE=Release
cmake --build /tmp/whisper.cpp/build -j --target whisper-cli
python3 tools/asr-bench/run_whisper.py \
  --whisper-cli /tmp/whisper.cpp/build/bin/whisper-cli \
  --model /path/to/ggml-base-q5_1.bin \
  --out tools/asr-bench/.results/whisper-base.json

python3 tools/asr-bench/score.py \
  --manifest tools/asr-bench/.samples/manifest.json \
  --results tools/asr-bench/.results/*.json \
  --out tools/asr-bench/.results/summary.json
```

`score.py` uses the same normalization as
`core/arabic/.../ArabicNormalizer.kt`, so the reported WER is what recite mode's
matcher will see, not a generic text metric.

## On-device

`run_android.sh` pushes the samples to a connected device, downloads the pinned
model through the real `FileAsrModelRepository` (same downloader, resume
metadata, checksum, and installer as Settings), transcribes every sample, and
pulls `vosk-android.json` for scoring:

```bash
ANDROID_SERIAL=emulator-5554 ./tools/asr-bench/run_android.sh
```

The first run downloads ~100 MB over the device's network. Results are written
to `tools/asr-bench/.results/`.

The Nawah ONNX engine has its own on-device check,
`data/src/androidTest/.../nawah/NawahOnnxDeviceTest.kt`. It reads the bundle
and samples from `/data/local/tmp/nawah` (push them first) and writes
`nawah-android.json` to the test package's external files directory. The exact
push/install/instrument commands are in the class KDoc.

## Limitations

- The samples are recitation, not the user's azkar recordings; WER here is
  indicative, not a guarantee for dua vocabulary.
- Desktop and on-device latency are not directly comparable; both are reported.
- whisper.cpp is measured through its CLI, so each utterance pays a process and
  model-load cost. `run_whisper.py` reports both wall time and an estimated
  decode-only time (wall time minus a measured silence run).
- Peak RSS is whole-process memory for Vosk, and the largest child process for
  whisper.cpp.
