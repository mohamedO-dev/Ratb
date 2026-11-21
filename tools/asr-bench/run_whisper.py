#!/usr/bin/env python3
"""Transcribe the fetched samples with whisper.cpp's CLI and record timing.

Each sample is a separate process, so the wall time includes model load. A short
silence run measures that load cost; ``estimatedDecodeMillis`` subtracts it so
the decode cost can be compared with Vosk's model-reuse numbers. Both are
reported because a real app pays the load cost once per session, not per ayah.

Build ``whisper-cli`` from https://github.com/ggml-org/whisper.cpp and download
a quantized GGML model (for example ``ggml-base-q5_1.bin``).
"""

from __future__ import annotations

import argparse
import platform
import re
import resource
import subprocess
import tempfile
import time
import wave
from pathlib import Path

from bench_common import load_manifest, wav_duration_seconds, write_json

TIMESTAMP = re.compile(r"^\s*\[[^\]]*\]\s*")


def write_silence(path: Path, seconds: float = 0.1) -> None:
    with wave.open(str(path), "wb") as audio:
        audio.setnchannels(1)
        audio.setsampwidth(2)
        audio.setframerate(16_000)
        audio.writeframes(b"\x00\x00" * int(16_000 * seconds))


def run_cli(cli: Path, model: Path, wav: Path, language: str, threads: int, beam: int) -> str:
    completed = subprocess.run(
        [
            str(cli),
            "-m",
            str(model),
            "-f",
            str(wav),
            "-l",
            language,
            "-t",
            str(threads),
            "-bs",
            str(beam),
            "-np",
        ],
        check=True,
        capture_output=True,
        text=True,
    )
    lines = [TIMESTAMP.sub("", line).strip() for line in completed.stdout.splitlines()]
    return " ".join(line for line in lines if line).strip()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--whisper-cli", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--language", default="ar")
    parser.add_argument("--threads", type=int, default=8)
    parser.add_argument("--beam", type=int, default=5)
    parser.add_argument("--label", default="whisper-cpp-desktop")
    args = parser.parse_args()

    samples = load_manifest(args.manifest)
    audio_dir = args.manifest.parent

    with tempfile.TemporaryDirectory() as directory:
        silence = Path(directory) / "silence.wav"
        write_silence(silence)
        started = time.perf_counter()
        run_cli(args.whisper_cli, args.model, silence, args.language, args.threads, args.beam)
        load_millis = (time.perf_counter() - started) * 1_000
        # One more silence run warms the page cache so every sample is measured evenly.
        run_cli(args.whisper_cli, args.model, silence, args.language, args.threads, args.beam)

    results = []
    for sample in samples:
        wav = audio_dir / sample["wav"]
        started = time.perf_counter()
        text = run_cli(args.whisper_cli, args.model, wav, args.language, args.threads, args.beam)
        wall_millis = (time.perf_counter() - started) * 1_000
        duration = wav_duration_seconds(wav)
        results.append(
            {
                "id": sample["id"],
                "durationSeconds": round(duration, 3),
                "wallMillis": round(wall_millis, 1),
                "decodeMillis": round(max(0.0, wall_millis - load_millis), 1),
                "text": text,
            }
        )
        print(f"{sample['id']} {wall_millis:8.1f} ms  {text}")

    write_json(
        args.out,
        {
            "engine": "whisper.cpp",
            "label": args.label,
            "host": platform.platform(),
            "machine": platform.machine(),
            "model": args.model.name,
            "modelBytes": args.model.stat().st_size,
            "threads": args.threads,
            "beamSize": args.beam,
            "modelLoadMillis": round(load_millis, 1),
            "peakRssMb": round(resource.getrusage(resource.RUSAGE_CHILDREN).ru_maxrss / 1024, 1),
            "samples": results,
        },
    )
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
