"""Shared Arabic normalization and scoring for the Sabbeh ASR benchmark.

The normalization is a direct port of the app's
``core/arabic/ArabicNormalizer.kt`` (search/default options): NFKC, lowercase,
tashkeel/Quranic-mark/tatweel removal, digit folding, letter unification,
punctuation removal, whitespace collapse. Reusing the app's pipeline keeps the
reported WER comparable to what recite mode will actually match.
"""

from __future__ import annotations

import json
import unicodedata
import wave
from dataclasses import dataclass
from pathlib import Path

IGNORED_RANGES = (
    (0x0610, 0x061A),
    (0x064B, 0x065F),
    (0x0670, 0x0670),
    (0x06D6, 0x06ED),
    (0x08D3, 0x08FF),
)

LETTER_FOLD = {
    "أ": "ا",
    "إ": "ا",
    "آ": "ا",
    "ٱ": "ا",
    "ى": "ي",
    "ی": "ي",
    "ة": "ه",
    "ؤ": "و",
    "ئ": "ي",
    "ک": "ك",
}


def _normalize_char(character: str) -> str | None:
    if character.isspace():
        return " "
    if character == "\u0640" or any(start <= ord(character) <= end for start, end in IGNORED_RANGES):
        return None
    if 0x0660 <= ord(character) <= 0x0669:
        character = str(ord(character) - 0x0660)
    elif 0x06F0 <= ord(character) <= 0x06F9:
        character = str(ord(character) - 0x06F0)
    else:
        character = LETTER_FOLD.get(character, character)
    return character if character.isalnum() else None


def normalize(text: str) -> str:
    folded = "".join(
        normalized
        for character in unicodedata.normalize("NFKC", text).lower()
        if (normalized := _normalize_char(character)) is not None
    )
    return " ".join(folded.split())


def _edit_distance(reference: list[str], hypothesis: list[str]) -> tuple[int, int, int, int]:
    """Return (substitutions, deletions, insertions, distance)."""
    rows = len(reference) + 1
    columns = len(hypothesis) + 1
    cost = [[0] * columns for _ in range(rows)]
    for row in range(rows):
        cost[row][0] = row
    for column in range(columns):
        cost[0][column] = column
    for row in range(1, rows):
        for column in range(1, columns):
            substitution = cost[row - 1][column - 1] + (
                0 if reference[row - 1] == hypothesis[column - 1] else 1
            )
            cost[row][column] = min(
                substitution,
                cost[row - 1][column] + 1,
                cost[row][column - 1] + 1,
            )

    substitutions = deletions = insertions = 0
    row, column = len(reference), len(hypothesis)
    while row > 0 or column > 0:
        if (
            row > 0
            and column > 0
            and cost[row][column]
            == cost[row - 1][column - 1] + (0 if reference[row - 1] == hypothesis[column - 1] else 1)
        ):
            if reference[row - 1] != hypothesis[column - 1]:
                substitutions += 1
            row -= 1
            column -= 1
        elif row > 0 and cost[row][column] == cost[row - 1][column] + 1:
            deletions += 1
            row -= 1
        else:
            insertions += 1
            column -= 1
    return substitutions, deletions, insertions, cost[-1][-1]


@dataclass
class SampleScore:
    sample_id: str
    reference_words: int
    substitutions: int
    deletions: int
    insertions: int
    word_errors: int
    character_errors: int
    reference_characters: int

    @property
    def wer(self) -> float:
        return self.word_errors / self.reference_words if self.reference_words else 0.0

    @property
    def cer(self) -> float:
        return (
            self.character_errors / self.reference_characters
            if self.reference_characters
            else 0.0
        )


def score_pair(sample_id: str, reference: str, hypothesis: str) -> SampleScore:
    reference_words = normalize(reference).split()
    hypothesis_words = normalize(hypothesis).split()
    substitutions, deletions, insertions, distance = _edit_distance(
        reference_words, hypothesis_words
    )
    reference_characters = "".join(reference_words)
    hypothesis_characters = "".join(hypothesis_words)
    character_errors = _edit_distance(
        list(reference_characters), list(hypothesis_characters)
    )[3]
    return SampleScore(
        sample_id=sample_id,
        reference_words=len(reference_words),
        substitutions=substitutions,
        deletions=deletions,
        insertions=insertions,
        word_errors=distance,
        character_errors=character_errors,
        reference_characters=len(reference_characters),
    )


def wav_duration_seconds(path: Path) -> float:
    with wave.open(str(path), "rb") as audio:
        return audio.getnframes() / float(audio.getframerate())


def percentile(values: list[float], fraction: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    index = min(len(ordered) - 1, max(0, round(fraction * (len(ordered) - 1))))
    return ordered[index]


def load_manifest(path: Path) -> list[dict]:
    return json.loads(path.read_text(encoding="utf-8"))["samples"]


def write_json(path: Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
