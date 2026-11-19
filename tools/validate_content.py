#!/usr/bin/env python3
"""Validate a candidate azkar content file before it enters the app bundle.

This checks structure and provenance fields, not religious textual accuracy.
Accuracy and attribution must be confirmed by a qualified reviewer.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from dataclasses import dataclass, field
from datetime import date
from pathlib import Path
from typing import Any

ARABIC_SCRIPT = re.compile(
    r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]"
)
PLACEHOLDERS = ("todo", "tbd", "lorem ipsum", "placeholder", "???")
REVIEW_STATUSES = {"unreviewed", "in_review", "approved"}
BOOK_STRING_FIELDS = (
    "key",
    "title",
    "author",
    "language",
    "sourceName",
    "sourceUrl",
    "license",
    "licenseUrl",
    "retrievedAt",
    "reviewStatus",
)


@dataclass
class ValidationResult:
    errors: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)
    chapters: int = 0
    azkar: int = 0
    sha256: str = ""

    @property
    def ok(self) -> bool:
        return not self.errors


def _is_non_empty_string(value: Any) -> bool:
    return isinstance(value, str) and bool(value.strip())


def _check_arabic(text: str, path: str, result: ValidationResult) -> None:
    if not ARABIC_SCRIPT.search(text):
        result.errors.append(f"{path}: does not contain Arabic-script characters")
    lowered = text.lower()
    for marker in PLACEHOLDERS:
        if marker in lowered:
            result.errors.append(f"{path}: contains placeholder marker {marker!r}")


def validate_document(
    document: Any,
    *,
    require_approved: bool = False,
    raw_bytes: bytes | None = None,
) -> ValidationResult:
    result = ValidationResult()
    if raw_bytes is not None:
        result.sha256 = hashlib.sha256(raw_bytes).hexdigest()

    if not isinstance(document, dict):
        result.errors.append("$: must be a JSON object")
        return result
    if document.get("formatVersion") != 1:
        result.errors.append("$.formatVersion: must be 1")

    book = document.get("book")
    if not isinstance(book, dict):
        result.errors.append("$.book: must be an object")
        book = {}
    else:
        _validate_book(book, result, require_approved=require_approved)

    chapters = document.get("chapters")
    if not isinstance(chapters, list) or not chapters:
        result.errors.append("$.chapters: must be a non-empty array")
        return result

    chapter_keys: set[str] = set()
    zekr_keys: set[str] = set()
    for chapter_index, chapter in enumerate(chapters):
        chapter_path = f"$.chapters[{chapter_index}]"
        if not isinstance(chapter, dict):
            result.errors.append(f"{chapter_path}: must be an object")
            continue
        chapter_key = chapter.get("key")
        if not _is_non_empty_string(chapter_key):
            result.errors.append(f"{chapter_path}.key: required")
        elif chapter_key in chapter_keys:
            result.errors.append(f"{chapter_path}.key: duplicate {chapter_key!r}")
        else:
            chapter_keys.add(chapter_key)
        if not _is_non_empty_string(chapter.get("title")):
            result.errors.append(f"{chapter_path}.title: required")

        azkar = chapter.get("azkar")
        if not isinstance(azkar, list) or not azkar:
            result.errors.append(f"{chapter_path}.azkar: must be a non-empty array")
            continue
        result.chapters += 1
        for zekr_index, zekr in enumerate(azkar):
            zekr_path = f"{chapter_path}.azkar[{zekr_index}]"
            if not isinstance(zekr, dict):
                result.errors.append(f"{zekr_path}: must be an object")
                continue
            result.azkar += 1
            _validate_zekr(zekr, zekr_path, zekr_keys, result)

    return result


def _validate_book(
    book: dict[str, Any],
    result: ValidationResult,
    *,
    require_approved: bool,
) -> None:
    for field_name in BOOK_STRING_FIELDS:
        if not _is_non_empty_string(book.get(field_name)):
            result.errors.append(f"$.book.{field_name}: required")
    if book.get("language") != "ar":
        result.errors.append("$.book.language: must be 'ar'")
    if book.get("reviewStatus") not in REVIEW_STATUSES:
        result.errors.append(
            "$.book.reviewStatus: must be unreviewed, in_review, or approved"
        )
    elif require_approved and book.get("reviewStatus") != "approved":
        result.errors.append(
            "$.book.reviewStatus: release bundles require 'approved'"
        )

    retrieved_at = book.get("retrievedAt")
    if _is_non_empty_string(retrieved_at):
        try:
            date.fromisoformat(retrieved_at)
        except ValueError:
            result.errors.append("$.book.retrievedAt: must be an ISO date (YYYY-MM-DD)")

    for field_name in ("sourceUrl", "licenseUrl"):
        value = book.get(field_name)
        if _is_non_empty_string(value) and not value.startswith(("https://", "http://")):
            result.warnings.append(f"$.book.{field_name}: expected an http(s) URL")


def _validate_zekr(
    zekr: dict[str, Any],
    path: str,
    zekr_keys: set[str],
    result: ValidationResult,
) -> None:
    key = zekr.get("key")
    if not _is_non_empty_string(key):
        result.errors.append(f"{path}.key: required")
    elif key in zekr_keys:
        result.errors.append(f"{path}.key: duplicate {key!r}")
    else:
        zekr_keys.add(key)

    text = zekr.get("arabicText")
    if not _is_non_empty_string(text):
        result.errors.append(f"{path}.arabicText: required")
    else:
        _check_arabic(text, path, result)

    repeat_count = zekr.get("repeatCount")
    if isinstance(repeat_count, bool) or not isinstance(repeat_count, int):
        result.errors.append(f"{path}.repeatCount: must be an integer")
    elif not 1 <= repeat_count <= 1000:
        result.errors.append(f"{path}.repeatCount: must be between 1 and 1000")

    if not _is_non_empty_string(zekr.get("sourceRef")):
        result.errors.append(f"{path}.sourceRef: required for provenance")


def _print_report(path: Path, result: ValidationResult) -> None:
    print(f"File: {path}")
    if result.sha256:
        print(f"SHA-256: {result.sha256}")
    print(f"Chapters: {result.chapters}; azkar: {result.azkar}")
    for warning in result.warnings:
        print(f"WARNING: {warning}")
    for error in result.errors:
        print(f"ERROR: {error}")
    print("Result: PASS" if result.ok else "Result: FAIL")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("content_file", type=Path)
    parser.add_argument(
        "--require-approved",
        action="store_true",
        help="fail unless the book's reviewStatus is 'approved'",
    )
    args = parser.parse_args(argv)

    try:
        raw = args.content_file.read_bytes()
        document = json.loads(raw)
    except OSError as exc:
        print(f"ERROR: cannot read {args.content_file}: {exc}", file=sys.stderr)
        return 2
    except json.JSONDecodeError as exc:
        print(f"ERROR: invalid JSON: {exc}", file=sys.stderr)
        return 2

    result = validate_document(
        document,
        require_approved=args.require_approved,
        raw_bytes=raw,
    )
    _print_report(args.content_file, result)
    return 0 if result.ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
