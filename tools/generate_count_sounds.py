#!/usr/bin/env python3
"""Regenerates the small count-feedback sounds shipped in `app/src/main/res/raw`.

The sounds deliberately mirror the haptics: one soft tick when a repetition is
counted, two ticks when the target is reached. They are synthesized here (no
recorded or third-party audio) so the app stays asset-free for licensing.

Usage: python3 tools/generate_count_sounds.py
"""

from __future__ import annotations

import math
import struct
import wave
from pathlib import Path

RATE = 22_050
OUT_DIR = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"

# (frequency Hz, amplitude 0..1, decay constant s)
TICK_LAYERS = ((1_500.0, 0.42, 0.012), (900.0, 0.22, 0.020))
ATTACK_S = 0.002


def tick(samples: int, offset: int, freq_shift: float = 1.0) -> list[float]:
    """One short click starting at `offset` samples inside a longer buffer."""
    buffer = [0.0] * samples
    length = int(0.09 * RATE)
    for index in range(length):
        if offset + index >= samples:
            break
        t = index / RATE
        attack = min(1.0, t / ATTACK_S)
        value = 0.0
        for frequency, amplitude, decay in TICK_LAYERS:
            value += amplitude * math.exp(-t / decay) * math.sin(
                2.0 * math.pi * frequency * freq_shift * t
            )
        buffer[offset + index] = attack * value
    return buffer


def write_wav(path: Path, samples: list[float]) -> None:
    frames = bytearray()
    for value in samples:
        clipped = max(-1.0, min(1.0, value))
        frames += struct.pack("<h", int(clipped * 32_767))
    with wave.open(str(path), "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(RATE)
        handle.writeframes(bytes(frames))


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    tick_buffer = tick(int(0.10 * RATE), 0)
    write_wav(OUT_DIR / "count_tick.wav", tick_buffer)

    complete_samples = int(0.30 * RATE)
    complete = [0.0] * complete_samples
    for offset_samples, shift in ((0, 1.0), (int(0.14 * RATE), 1.27)):
        layer = tick(complete_samples, offset_samples, shift)
        complete = [a + b for a, b in zip(complete, layer)]
    write_wav(OUT_DIR / "count_complete.wav", complete)

    for name in ("count_tick.wav", "count_complete.wav"):
        (OUT_DIR / name).stat()
        print(f"wrote {OUT_DIR / name}")


if __name__ == "__main__":
    main()
