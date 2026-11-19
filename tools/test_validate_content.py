#!/usr/bin/env python3
"""Unit tests for tools/validate_content.py."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from validate_content import validate_document  # noqa: E402


def candidate_document() -> dict:
    return {
        "formatVersion": 1,
        "book": {
            "key": "test-book",
            "title": "عنوان تجريبي",
            "author": "مؤلف تجريبي",
            "language": "ar",
            "sourceName": "مصدر تجريبي",
            "sourceUrl": "https://example.invalid/source",
            "license": "MIT",
            "licenseUrl": "https://example.invalid/license",
            "retrievedAt": "2026-11-19",
            "reviewStatus": "approved",
        },
        "chapters": [
            {
                "key": "test-chapter",
                "title": "فصل تجريبي",
                "azkar": [
                    {
                        "key": "test-zekr",
                        "arabicText": "نص تجريبي",
                        "repeatCount": 1,
                        "sourceRef": "مرجع تجريبي",
                    }
                ],
            }
        ],
    }


class ValidateContentTest(unittest.TestCase):
    def test_valid_approved_candidate_passes(self) -> None:
        raw = json.dumps(candidate_document(), ensure_ascii=False).encode()
        result = validate_document(
            candidate_document(),
            require_approved=True,
            raw_bytes=raw,
        )

        self.assertTrue(result.ok, result.errors)
        self.assertEqual(1, result.chapters)
        self.assertEqual(1, result.azkar)
        self.assertEqual(64, len(result.sha256))

    def test_release_gate_rejects_unreviewed_candidate(self) -> None:
        document = candidate_document()
        document["book"]["reviewStatus"] = "unreviewed"

        normal = validate_document(document)
        release = validate_document(document, require_approved=True)

        self.assertTrue(normal.ok, normal.errors)
        self.assertFalse(release.ok)
        self.assertTrue(any("approved" in error for error in release.errors))

    def test_duplicate_zekr_key_is_rejected(self) -> None:
        document = candidate_document()
        document["chapters"][0]["azkar"].append(
            {
                "key": "test-zekr",
                "arabicText": "نص تجريبي آخر",
                "repeatCount": 3,
                "sourceRef": "مرجع تجريبي",
            }
        )

        result = validate_document(document)

        self.assertFalse(result.ok)
        self.assertTrue(any("duplicate" in error for error in result.errors))

    def test_repeat_count_bounds_are_enforced(self) -> None:
        document = candidate_document()
        document["chapters"][0]["azkar"][0]["repeatCount"] = 1001

        result = validate_document(document)

        self.assertFalse(result.ok)
        self.assertTrue(any("repeatCount" in error for error in result.errors))

    def test_non_arabic_text_is_rejected(self) -> None:
        document = candidate_document()
        document["chapters"][0]["azkar"][0]["arabicText"] = "Latin only"

        result = validate_document(document)

        self.assertFalse(result.ok)
        self.assertTrue(any("Arabic-script" in error for error in result.errors))

    def test_placeholder_marker_is_rejected(self) -> None:
        document = candidate_document()
        document["chapters"][0]["azkar"][0]["arabicText"] = "TODO نص تجريبي"

        result = validate_document(document)

        self.assertFalse(result.ok)
        self.assertTrue(any("placeholder" in error for error in result.errors))

    def test_wrong_format_version_is_rejected(self) -> None:
        document = candidate_document()
        document["formatVersion"] = 2

        result = validate_document(document)

        self.assertFalse(result.ok)
        self.assertTrue(any("formatVersion" in error for error in result.errors))


if __name__ == "__main__":
    unittest.main()
