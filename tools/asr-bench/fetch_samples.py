#!/usr/bin/env python3
"""Fetch the public Arabic samples listed in samples.json and make 16 kHz mono WAVs.

Audio is intentionally not committed. The generated directory contains the WAVs
plus a manifest.json that the desktop runners and the on-device test consume.
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import tempfile
import urllib.request
from pathlib import Path

from bench_common import write_json


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--samples", type=Path, default=Path(__file__).with_name("samples.json"))
    parser.add_argument("--out", type=Path, required=True, help="Output directory for WAVs")
    parser.add_argument("--ffmpeg", default="ffmpeg", help="ffmpeg executable")
    args = parser.parse_args()

    if shutil.which(args.ffmpeg) is None:
        parser.error(f"{args.ffmpeg} is required to convert the public MP3 samples")

    samples = json.loads(args.samples.read_text(encoding="utf-8"))["samples"]
    args.out.mkdir(parents=True, exist_ok=True)
    manifest_samples = []

    for sample in samples:
        wav_path = args.out / f"{sample['id']}.wav"
        if not wav_path.is_file() or wav_path.stat().st_size < 1_000:
            with tempfile.TemporaryDirectory() as directory:
                mp3_path = Path(directory) / f"{sample['id']}.mp3"
                print(f"fetching {sample['id']} ({sample['ayah']})")
                urllib.request.urlretrieve(sample["url"], mp3_path)
                subprocess.run(
                    [
                        args.ffmpeg,
                        "-y",
                        "-loglevel",
                        "error",
                        "-i",
                        str(mp3_path),
                        "-ac",
                        "1",
                        "-ar",
                        "16000",
                        "-c:a",
                        "pcm_s16le",
                        str(wav_path),
                    ],
                    check=True,
                )
        manifest_samples.append(
            {
                "id": sample["id"],
                "ayah": sample["ayah"],
                "wav": wav_path.name,
                "reference": sample["reference"],
            }
        )

    write_json(
        args.out / "manifest.json",
        {"language": "ar", "sampleRate": 16000, "samples": manifest_samples},
    )
    print(f"wrote {len(manifest_samples)} samples to {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
