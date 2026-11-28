#!/usr/bin/env python3
"""Transcribe the ASR bench samples with the Nawah ONNX bundle (desktop).

This is the no-PyTorch counterpart of run_nawah.py: it loads the published
ONNX export (encoder/decoder/joiner), the `config.json` and the tokenizer, and
feeds the fbank graph that ships in the APK. It exercises the same four-graph
pipeline and greedy TDT decode as `NawahModel.kt`, so it is the parity check for
the on-device engine.

Requires onnxruntime, numpy and soundfile (see tools/asr-bench/README.md).

Example:
  python3 tools/asr-bench/run_nawah_onnx.py \\
    --onnx-dir /tmp/nawah \\
    --fbank data/src/main/assets/nawah/fbank.onnx \\
    --samples tools/asr-bench/.samples \\
    --out /tmp/nawah-onnx.json
"""

from __future__ import annotations

import argparse
import json
import time
from pathlib import Path

import numpy as np
import onnxruntime as ort
import soundfile as sf

SAMPLE_RATE = 16_000


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--onnx-dir", required=True, type=Path)
    parser.add_argument("--fbank", required=True, type=Path)
    parser.add_argument("--samples", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--threads", type=int, default=2)
    return parser.parse_args()


def graph_file(
    onnx_dir: Path, base: str, ort_name: str, quantized: str | None = None
) -> Path:
    """Prefer a converted ORT graph, then a quantized ONNX, then the base ONNX."""
    for name in (ort_name, quantized, base):
        if name is not None and (onnx_dir / name).is_file():
            return onnx_dir / name
    raise FileNotFoundError(f"Missing Nawah graph: {base}")


class NawahOnnx:
    def __init__(self, onnx_dir: Path, fbank: Path, threads: int) -> None:
        options = ort.SessionOptions()
        options.intra_op_num_threads = threads
        options.inter_op_num_threads = 1
        options.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        providers = ["CPUExecutionProvider"]

        self.config = json.loads((onnx_dir / "config.json").read_text(encoding="utf-8"))
        tokenizer = json.loads(
            (onnx_dir / "tokenizer_bpe1024.json").read_text(encoding="utf-8")
        )
        vocab = tokenizer["model"]["vocab"]
        self.id_to_token = [None] * len(vocab)
        for token, index in vocab.items():
            self.id_to_token[index] = token
        if len(self.id_to_token) != self.config["vocab_size"]:
            raise SystemExit("tokenizer/config vocabulary mismatch")

        self.encoder_path = graph_file(
            onnx_dir, "encoder.int8.onnx", "encoder.int8.ort"
        )
        self.fbank = ort.InferenceSession(str(fbank), options, providers=providers)
        self.encoder = ort.InferenceSession(
            str(self.encoder_path), options, providers=providers
        )
        self.decoder = ort.InferenceSession(
            str(graph_file(onnx_dir, "decoder.onnx", "decoder.ort", "decoder.int8.onnx")),
            options,
            providers=providers,
        )
        self.joiner = ort.InferenceSession(
            str(graph_file(onnx_dir, "joiner.onnx", "joiner.ort", "joiner.int8.onnx")),
            options,
            providers=providers,
        )

    def transcribe(self, wav: np.ndarray) -> str:
        blank = self.config["blank_id"]
        vocab_size = self.config["vocab_size"]
        durations = self.config["durations"]
        layers = self.config["pred_layers"]
        hidden = self.config["pred_hidden"]
        state = (np.zeros((layers, 1, hidden), np.float32),) * 2

        feats = self.fbank.run(None, {"wav": wav.astype(np.float32)})[0]
        encoded = self.encoder.run(None, {"features": feats})[0][0]
        pred, h, c = self.decoder.run(
            None, {"token": np.array([[blank]], np.int64), "h": state[0], "c": state[1]}
        )

        tokens: list[int] = []
        frame = 0
        symbols = 0
        while frame < encoded.shape[0]:
            logits = self.joiner.run(
                None, {"enc": encoded[frame : frame + 1], "pred": pred}
            )[0][0]
            token = int(np.argmax(logits[:vocab_size]))
            duration = durations[int(np.argmax(logits[vocab_size:]))]
            if token == blank:
                frame += max(duration, 1)
                symbols = 0
                continue
            tokens.append(token)
            pred, h, c = self.decoder.run(
                None, {"token": np.array([[token]], np.int64), "h": h, "c": c}
            )
            symbols += 1
            frame += duration
            if duration > 0:
                symbols = 0
            elif symbols >= self.config["max_symbols_per_frame"]:
                frame += 1
                symbols = 0

        text = "".join(
            self.id_to_token[token].replace("\u2581", " ")
            for token in tokens
            if token not in (0, 1)
        )
        return text.strip()


def main() -> None:
    args = parse_args()
    manifest = json.loads((args.samples / "manifest.json").read_text())["samples"]

    started = time.perf_counter()
    engine = NawahOnnx(args.onnx_dir, args.fbank, args.threads)
    load_ms = (time.perf_counter() - started) * 1000

    results = []
    for sample in manifest:
        wav, rate = sf.read(
            str(args.samples / sample["wav"]), dtype="float32", always_2d=True
        )
        if rate != SAMPLE_RATE:
            raise SystemExit(f"unexpected sample rate {rate} for {sample['id']}")
        mono = wav[:, 0]

        started = time.perf_counter()
        text = engine.transcribe(mono)
        decode_ms = (time.perf_counter() - started) * 1000
        print(f"{sample['id']}: {decode_ms:.0f} ms", flush=True)

        results.append(
            {
                "id": sample["id"],
                "text": text,
                "decodeMillis": decode_ms,
                "durationSeconds": len(mono) / SAMPLE_RATE,
            }
        )

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(
        json.dumps(
            {
                "engine": "nawah-onnx/onnxruntime",
                "label": "nawah-onnx-desktop",
                "model": "Nawah-ASR-60M-Max-Arabic-ONNX",
                "modelBytes": engine.encoder_path.stat().st_size,
                "modelLoadMillis": round(load_ms, 1),
                "host": "desktop",
                "samples": results,
            },
            ensure_ascii=False,
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
