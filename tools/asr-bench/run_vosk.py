#!/usr/bin/env python3
"""Transcribe the fetched samples with a Vosk model and record timing.

The model is loaded once and reused, matching the app's VoskModelCache. Requires
the ``vosk`` Python package (``pip install vosk``).
"""

from __future__ import annotations

import argparse
import json
import platform
import resource
import time
import wave
from pathlib import Path

from bench_common import load_manifest, wav_duration_seconds, write_json


def transcribe(model, wav_path: Path) -> str:
    from vosk import KaldiRecognizer

    with wave.open(str(wav_path), "rb") as audio:
        if audio.getframerate() != 16_000 or audio.getnchannels() != 1:
            raise ValueError(f"{wav_path} must be 16 kHz mono")
        recognizer = KaldiRecognizer(model, 16_000.0)
        recognizer.SetWords(False)
        segments: list[str] = []
        while True:
            data = audio.readframes(4_000)
            if not data:
                break
            if recognizer.AcceptWaveform(data):
                text = json.loads(recognizer.Result()).get("text", "").strip()
                if text:
                    segments.append(text)
        final = json.loads(recognizer.FinalResult()).get("text", "").strip()
        if final:
            segments.append(final)
    return " ".join(segments).strip()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--model", type=Path, required=True, help="Unpacked Vosk model directory")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--label", default="vosk-desktop")
    args = parser.parse_args()

    from vosk import Model, SetLogLevel

    SetLogLevel(-1)
    samples = load_manifest(args.manifest)
    audio_dir = args.manifest.parent

    started = time.perf_counter()
    model = Model(str(args.model))
    load_millis = (time.perf_counter() - started) * 1_000

    results = []
    for sample in samples:
        wav = audio_dir / sample["wav"]
        started = time.perf_counter()
        text = transcribe(model, wav)
        decode_millis = (time.perf_counter() - started) * 1_000
        duration = wav_duration_seconds(wav)
        results.append(
            {
                "id": sample["id"],
                "durationSeconds": round(duration, 3),
                "decodeMillis": round(decode_millis, 1),
                "text": text,
            }
        )
        print(f"{sample['id']} {decode_millis:7.1f} ms  {text}")

    write_json(
        args.out,
        {
            "engine": "vosk",
            "label": args.label,
            "host": platform.platform(),
            "machine": platform.machine(),
            "model": args.model.name,
            "modelBytes": sum(path.stat().st_size for path in args.model.rglob("*") if path.is_file()),
            "modelLoadMillis": round(load_millis, 1),
            "peakRssMb": round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024, 1),
            "samples": results,
        },
    )
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
