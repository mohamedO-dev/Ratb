# Handover — Sabbeh after M6 scope changes

**Date:** 2026-11-21
**Branch:** `main` (last committed: `28c5e41`, M5 ASR work; the M6 + this
session's changes are in the working tree)

## What changed in this session

The product no longer has text-to-speech, transcription is live while the user
speaks, and the stop button is reliable.

### 1. TTS removed

- Deleted `AndroidTtsSynthesizer`, `TtsCacheStore`, `TtsCacheKey`, and the TTS
  cache-key test.
- `AudioResolver` now returns `Ready` for an attached recording,
  `NoAudioAttached`, or `AttachedAudioUnavailable`; it never synthesizes.
- Reader banner offers **Attach audio** when nothing is attached, **Remove
  audio** for a broken attachment, and retry for playback failures.
- Removed `reader_tts_*` / `reader_install_voice_data` strings in both locales;
  added `reader_no_audio_attached` and `reader_attach_audio_action`.
- Docs updated: `README.md`, `docs/ARCHITECTURE.md`, `docs/AUDIO_PLAYBACK.md`,
  `docs/THIRD_PARTY.md`, `docs/DEVICE_SETUP.md`; `PLAN.md` §9 carries a
  scope-change note.
- The microphone test and recite screens are unchanged in behavior.

### 2. Real-time transcription

- Vosk is a streaming recognizer and already published partials per frame.
- whisper (the shipped default) now publishes a throttled partial every
  **1.2 s** once **0.8 s** of audio exists (was 2.5 s / 2.0 s), decoding only
  the latest **15 s** window so partial latency stays flat as the buffer grows.
  The final decode still uses the whole utterance.
- `PcmBuffer.tail(...)` was added for the partial window and is unit-tested.

### 3. Stop button fixed

Root cause: the capture loop blocked in `AudioRecord.read`, and a stop only set
a flag that was checked at the top of the loop. While whisper was mid-decode the
UI also stayed on "Listening", so taps looked ignored.

- Both engines' `stop()`/`cancel()` now call `recorder.stop()` to unblock the
  read, then join the capture job with a **4 s** timeout; a stuck job is
  cancelled. A negative read caused by that stop is no longer reported as an
  error.
- `AsrTestViewModel` and `ReciteViewModel` expose `isStopping`, show
  "Stopping…", disable the button while stopping, and abort the session after a
  **6 s** UI timeout so the microphone is always released.
- This changes state, so the existing Compose screens now render a stopping
  state instead of appearing frozen.

### 4. Nawah-ASR evaluated (not yet integrated)

The checkpoint at `~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic`
(239 MB, SHA-256 `0a2a98be…c483bbb`) was run on the same twelve Quran clips
through `parakeet_model.transcribe`, PyTorch 2.15 CPU, 2 threads:

| Engine | WER | CER | Mean decode | RTF |
|---|---|---|---|---|
| **Nawah-ASR-60M** | **8.3%** | **2.7%** | **87 ms** | **0.017** |
| whisper small q5_1, beam 5 | 16.7% | 5.9% | 2826 ms | 0.55 |

Eleven of twelve ayahs are exact after app normalization; the four remaining
word errors are hamza/spelling variants. Raw output is in
`docs/asr-bench-results/nawah-60m.json` / `.md`, and the method is recorded in
`docs/ASR_EVALUATION.md`. The model is a PyTorch checkpoint, so it cannot ship
on Android yet; whisper small remains the default until an ONNX build exists.

## Verification run

- `:app:compileDebugKotlin`, `:app:assembleDebug`, `:app:lintDebug` — pass.
- `:app:testDebugUnitTest :data:testDebugUnitTest :domain:test
  :core:arabic:test :core:model:test` — pass.
- `ktlintCheck detekt` — pass.
- No device/emulator run this session; the stop-button behavior was not
  exercised on hardware.

## Remaining work

1. **Nawah on-device engine (recommended next milestone).**
   Export `encoder` / `decoder` / `joiner` to ONNX and integrate through
   `onnxruntime-android` (sherpa-onnx already decodes `nemo_transducer` TDT
   graphs). Requirements:
   - 128-mel kaldi fbank parity: 25 ms window, 10 ms shift, povey, no dither,
     `snip_edges=false`, ×32768 scaling, 16 kHz mono.
   - TDT greedy decode with durations `[0,1,2,3,4]`, blank 0, token cap per
     frame; 1024-unit Metaspace BPE.
   - Stream partials every 300–500 ms with a bounded left context; final decode
     on stop/silence. Never log transcripts.
   - New `AsrEngine.NAWAH` (or reuse `WHISPER` slot), catalog entry with pinned
     SHA-256 and download size, idle unload, and the same model-manager path.
   - Acceptance: WER within ~2 points of the desktop 8.3% on the same twelve
     clips, and RTF < 0.5 on the API 36 emulator.
2. **Test on the Xiaomi Mi 9T.** Installs still fail with MIUI
   `INSTALL_FAILED_USER_RESTRICTED` while locked. Unlock, enable
   "Install via USB", then check mic capture, stop latency, and phone RTF.
3. **Live word-level feedback.** With Nawah, emit stable partial tokens so
   recite mode can highlight words as they are spoken instead of only at final.
4. **Finish the TTS cleanup** if any UI copy elsewhere still implies listen mode
   without an attachment (search `docs/` and `PLAN.md`; the plan is otherwise a
   historical record).
5. **Push to GitHub.** No git remote is configured and `gh` is not installed.
   Add the remote URL, exclude `freebuff-chat-*.md` (local transcript export),
   then push.

## Copy-paste prompt for the next session

> Continue the Sabbeh Android app (`~/Documents/code/azkar_app`). TTS is gone,
> ASR partials are live, and the stop button now unblocks capture with a
> timeout. Next: integrate Nawah-ASR-60M on device. Use the local checkpoint at
> `~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic`
> (`nawah_asr_60m_max_arabic.pt`, 239 MB, sha256
> `0a2a98beb49973845cf86a1dbad0f2170a3ac77c707d4a4a45beedc818483bbb`) and
> `tokenizer_bpe1024.json`; desktop accuracy is 8.3% WER / 2.7% CER at RTF 0.017
> on the 12 benchmark clips. Export encoder/decoder/joiner to ONNX, run them via
> `onnxruntime-android` with NeMo-TDT greedy decoding, kaldi 128-mel fbank
> parity, and streaming partials every ~400 ms. Add it to the model catalog
> (pinned checksum, download size, idle unload) behind a new engine option while
> whisper small stays the fallback, then verify on the API 36 emulator with
> `tools/asr-bench` and report WER/RTF. Do not log transcripts. Finally, check
> the stop button on a real recording session on the emulator and on the Mi 9T
> if it accepts installs.
