#!/usr/bin/env python3
"""Score ASR benchmark result files against the fetched sample manifest.

Corpus WER/CER are computed after the app's Arabic normalization. Latency uses
the per-utterance decode time reported by each runner; RTF is total decode time
divided by total audio duration.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from bench_common import load_manifest, percentile, score_pair, wav_duration_seconds


def summarize(results: dict, references: dict[str, str], durations: dict[str, float]) -> dict:
    scores = []
    decode_seconds = 0.0
    audio_seconds = 0.0
    for sample in results["samples"]:
        sample_id = sample["id"]
        reference = references[sample_id]
        score = score_pair(sample_id, reference, sample["text"])
        scores.append(score)
        decode_seconds += (sample.get("decodeMillis") or sample.get("wallMillis") or 0) / 1_000
        audio_seconds += durations.get(sample_id) or sample["durationSeconds"]

    word_errors = sum(score.word_errors for score in scores)
    reference_words = sum(score.reference_words for score in scores)
    character_errors = sum(score.character_errors for score in scores)
    reference_characters = sum(score.reference_characters for score in scores)
    latencies = [
        (sample.get("decodeMillis") or sample.get("wallMillis") or 0) for sample in results["samples"]
    ]

    return {
        "label": results.get("label", results["engine"]),
        "engine": results["engine"],
        "model": results.get("model"),
        "modelBytes": results.get("modelBytes"),
        "wer": round(word_errors / reference_words, 4) if reference_words else None,
        "cer": round(character_errors / reference_characters, 4) if reference_characters else None,
        "wordErrors": word_errors,
        "referenceWords": reference_words,
        "meanDecodeMillis": round(sum(latencies) / len(latencies), 1) if latencies else None,
        "p95DecodeMillis": round(percentile(latencies, 0.95), 1),
        "rtf": round(decode_seconds / audio_seconds, 3) if audio_seconds else None,
        "peakRssMb": results.get("peakRssMb"),
        "modelLoadMillis": results.get("modelLoadMillis"),
        "host": results.get("host"),
        "samples": [
            {
                "id": score.sample_id,
                "wer": round(score.wer, 3),
                "substitutions": score.substitutions,
                "deletions": score.deletions,
                "insertions": score.insertions,
                "referenceWords": score.reference_words,
            }
            for score in scores
        ],
    }


def markdown(summaries: list[dict]) -> str:
    header = (
        "| Engine / model | WER | CER | Mean decode | p95 decode | RTF | Peak RSS | Model size |\n"
        "|---|---|---|---|---|---|---|---|\n"
    )
    rows = []
    for summary in summaries:
        model_mb = (
            f"{summary['modelBytes'] / (1024 * 1024):.0f} MB"
            if summary.get("modelBytes")
            else "n/a"
        )
        rss = f"{summary['peakRssMb']:.0f} MB" if summary.get("peakRssMb") else "n/a"
        rows.append(
            "| {label} | {wer:.1%} | {cer:.1%} | {mean:.0f} ms | {p95:.0f} ms | {rtf:.2f} | {rss} | {model} |".format(
                label=summary["label"],
                wer=summary["wer"] or 0,
                cer=summary["cer"] or 0,
                mean=summary["meanDecodeMillis"] or 0,
                p95=summary["p95DecodeMillis"] or 0,
                rtf=summary["rtf"] or 0,
                rss=rss,
                model=model_mb,
            )
        )
    return header + "\n".join(rows)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--results", type=Path, nargs="+", required=True)
    parser.add_argument("--out", type=Path, help="Write the summary JSON here")
    parser.add_argument("--markdown", type=Path, help="Write the markdown table here")
    args = parser.parse_args()

    samples = load_manifest(args.manifest)
    references = {sample["id"]: sample["reference"] for sample in samples}
    durations = {}
    for sample in samples:
        wav = args.manifest.parent / sample["wav"]
        if wav.is_file():
            durations[sample["id"]] = wav_duration_seconds(wav)

    summaries = []
    for path in args.results:
        results = json.loads(path.read_text(encoding="utf-8"))
        if not isinstance(results.get("samples"), list):
            continue
        summaries.append(summarize(results, references, durations))

    table = markdown(summaries)
    print(table)
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(
            json.dumps({"samples": len(samples), "engines": summaries}, ensure_ascii=False, indent=2)
            + "\n",
            encoding="utf-8",
        )
    if args.markdown:
        args.markdown.parent.mkdir(parents=True, exist_ok=True)
        args.markdown.write_text(table + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
