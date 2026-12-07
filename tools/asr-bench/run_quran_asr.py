#!/usr/bin/env python3
"""Transcribe the ASR bench samples with Abdou/quran-asr-small (sherpa-onnx).

This is the reference runner for the Quran ASR experiment. The app reimplements
the same 80-bin Kaldi fbank and greedy CTC decode in Kotlin, so this runner is
the parity check for `QuranAsrModel.kt`.

Requires sherpa-onnx, soundfile and numpy (see tools/asr-bench/README.md).

Example:
  python3 tools/asr-bench/run_quran_asr.py \\
    --model /tmp/quran-asr/model.int8.onnx \\
    --tokens /tmp/quran-asr/tokens.txt \\
    --samples tools/asr-bench/.samples \\
    --out /tmp/quran-asr-small.json
"""

from __future__ import annotations

import argparse
import json
import time
from pathlib import Path

import sherpa_onnx
import soundfile as sf


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", required=True, type=Path)
    parser.add_argument("--tokens", required=True, type=Path)
    parser.add_argument("--samples", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--spelling", type=Path)
    parser.add_argument("--threads", type=int, default=2)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    manifest = json.loads((args.samples / "manifest.json").read_text(encoding="utf-8"))
    spelling = (
        json.loads(args.spelling.read_text(encoding="utf-8")) if args.spelling else {}
    )

    started = time.perf_counter()
    recognizer = sherpa_onnx.OfflineRecognizer.from_zipformer_ctc(
        model=str(args.model),
        tokens=str(args.tokens),
        num_threads=args.threads,
    )
    load_millis = (time.perf_counter() - started) * 1000

    rows = []
    total_decode = 0.0
    total_audio = 0.0
    for sample in manifest["samples"]:
        audio, sample_rate = sf.read(
            args.samples / sample["wav"], dtype="float32", always_2d=True
        )
        audio = audio.mean(axis=1)
        if sample_rate != 16_000:
            raise SystemExit(f"unexpected sample rate {sample_rate}")

        started = time.perf_counter()
        stream = recognizer.create_stream()
        stream.accept_waveform(16_000, audio)
        recognizer.decode_stream(stream)
        decode_millis = (time.perf_counter() - started) * 1000

        text = stream.result.text
        if spelling:
            words = text.replace("▁", " ").split()
            text = " ".join(spelling.get(word, word) for word in words)

        duration = len(audio) / 16_000
        total_decode += decode_millis / 1000
        total_audio += duration
        rows.append(
            {
                "id": sample["id"],
                "ayah": sample["ayah"],
                "reference": sample["reference"],
                "text": text,
                "durationSeconds": duration,
                "decodeMillis": decode_millis,
            }
        )
        print(f"{sample['id']} {decode_millis:6.0f}ms  {text}", flush=True)

    payload = {
        "engine": "quran-asr-small/sherpa-onnx",
        "label": "quran-asr-small-int8",
        "model": "Abdou/quran-asr-small int8",
        "modelBytes": args.model.stat().st_size,
        "host": f"desktop CPU, {args.threads} threads",
        "modelLoadMillis": round(load_millis, 1),
        "rtf": round(total_decode / total_audio, 3),
        "samples": rows,
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n")
    print(f"RTF {payload['rtf']} load {load_millis:.0f}ms")


if __name__ == "__main__":
    main()
