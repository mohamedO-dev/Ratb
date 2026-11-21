#!/usr/bin/env python3
"""Transcribe the ASR bench samples with Nawah-ASR-60M (PyTorch, desktop).

The checkpoint and its model code are not vendored: point --nawah-dir at a local
clone of oddadmix/Nawah-ASR-60M-Max-Arabic and --weights at the downloaded
`nawah_asr_60m_max_arabic.pt`. Requires torch, torchaudio, tokenizers and
soundfile (see tools/asr-bench/README.md).

Example:
  python3 tools/asr-bench/run_nawah.py \
    --nawah-dir ~/Documents/code/voice_project/Nawah-ASR-60M-Max-Arabic \
    --weights /tmp/nawah-bench/nawah_asr_60m_max_arabic.pt \
    --samples tools/asr-bench/.samples \
    --out docs/asr-bench-results/nawah-60m.json
"""

from __future__ import annotations

import argparse
import json
import resource
import sys
import time
from pathlib import Path

import soundfile as sf
import torch


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--nawah-dir", required=True, type=Path)
    parser.add_argument("--weights", required=True, type=Path)
    parser.add_argument("--samples", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--threads", type=int, default=2)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    torch.set_num_threads(args.threads)
    sys.path.insert(0, str(args.nawah_dir))
    import parakeet_model as parakeet  # noqa: E402
    from tokenizers import Tokenizer  # noqa: E402

    manifest = json.loads((args.samples / "manifest.json").read_text())["samples"]
    tokenizer = Tokenizer.from_file(str(args.nawah_dir / "tokenizer_bpe1024.json"))

    load_started = time.perf_counter()
    model = parakeet.load(str(args.weights), device="cpu")
    load_ms = (time.perf_counter() - load_started) * 1000

    results = []
    for sample in manifest:
        wav, rate = sf.read(
            str(args.samples / sample["wav"]), dtype="float32", always_2d=True
        )
        if rate != 16_000:
            raise SystemExit(f"unexpected sample rate {rate} for {sample['id']}")
        mono = torch.from_numpy(wav.mean(axis=1))
        started = time.perf_counter()
        text = parakeet.transcribe(model, mono, tokenizer)
        decode_ms = (time.perf_counter() - started) * 1000
        results.append(
            {
                "id": sample["id"],
                "durationSeconds": round(len(mono) / 16_000, 3),
                "decodeMillis": round(decode_ms, 1),
                "text": text.strip(),
            }
        )
        print(f"{sample['id']}: {decode_ms:7.1f} ms  {text.strip()}", flush=True)

    payload = {
        "engine": "nawah-ctranslate/pytorch",
        "label": "nawah-asr-60m-max-arabic",
        "host": f"{sys.platform}-{torch.backends.cpu.get_cpu_capability()}",
        "model": args.weights.name,
        "modelBytes": args.weights.stat().st_size,
        "threads": args.threads,
        "modelLoadMillis": round(load_ms, 1),
        "peakRssMb": round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024, 1),
        "samples": results,
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(payload, ensure_ascii=False, indent=2))
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()
