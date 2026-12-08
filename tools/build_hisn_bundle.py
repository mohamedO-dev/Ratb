#!/usr/bin/env python3
"""Build the bundled Hisn al-Muslim content file from the MIT dataset.

Source: https://github.com/asellam/HisnElMuslim (hisn.json).
The dataset is a JSON object: chapter title -> {"Audio": ..., "Adhkar": [...]}.

Usage:
    python3 tools/build_hisn_bundle.py path/to/hisn.json \
        data/src/main/assets/content/hisn_al_muslim.json

Then run: python3 tools/validate_content.py <output>
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path

SOURCE_URL = "https://github.com/asellam/HisnElMuslim"
SOURCE_NAME = "HisnElMuslim dataset by Abdellah SELLAM"
SOURCE_COMMIT = "872764ca013116c905f7fc9c3dc972c27cd37d4a"
LICENSE = "MIT"
LICENSE_URL = "https://github.com/asellam/HisnElMuslim/blob/main/LICENSE.md"
RETRIEVED_AT = "2026-11-25"

TASHKEEL = re.compile("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED]")
WHITESPACE = re.compile(r"\s+")
LETTER_VARIANTS = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ى": "ي", "ة": "ه"})

ISTIADHA = "أَعُوذُ بِاللَّهِ مِنَ الشَّيْطَانِ الرَّجِيمِ"
BASMALA = "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"
QUL_STARTS = (
    "قُلْ هُوَ اللَّهُ أَحَدٌ",
    "قُلْ أَعُوذُ بِرَبِّ الْفَلَقِ",
    "قُلْ أَعُوذُ بِرَبِّ النَّاسِ",
)


def _normalize(text: str) -> str:
    """Fold tashkeel and letter variants for matching only, never for output."""
    text = TASHKEEL.sub("", text)
    text = text.translate(LETTER_VARIANTS)
    return WHITESPACE.sub(" ", text).strip()


ISTIADHA_NORMALIZED = _normalize(ISTIADHA)
BASMALA_NORMALIZED = _normalize(BASMALA)
QUL_STARTS_NORMALIZED = tuple(_normalize(start) for start in QUL_STARTS)


def _normalized_index_map(text: str) -> tuple[str, list[int]]:
    """Return the normalized text plus, for each normalized character, its index."""
    characters: list[str] = []
    source_indices: list[int] = []
    for index, character in enumerate(text):
        if TASHKEEL.match(character):
            continue
        folded = character.translate(LETTER_VARIANTS)
        if folded.isspace():
            if characters and characters[-1] == " ":
                continue
            folded = " "
        characters.append(folded)
        source_indices.append(index)
    return "".join(characters), source_indices


def _istiadha_spans(text: str) -> list[tuple[int, int]]:
    normalized, source_indices = _normalized_index_map(text)
    spans = []
    offset = 0
    while True:
        found = normalized.find(ISTIADHA_NORMALIZED, offset)
        if found < 0:
            return spans
        spans.append(
            (
                source_indices[found],
                source_indices[found + len(ISTIADHA_NORMALIZED) - 1] + 1,
            )
        )
        offset = found + len(ISTIADHA_NORMALIZED)


def _strip_leading_label(text: str, label: str) -> str:
    normalized, source_indices = _normalized_index_map(text)
    stripped = normalized.lstrip()
    label_normalized = _normalize(label)
    if not stripped.startswith(label_normalized):
        return text
    start = len(normalized) - len(stripped)
    end = source_indices[start + len(label_normalized) - 1] + 1
    while end < len(text) and TASHKEEL.match(text[end]):
        end += 1
    rest = text[end:].lstrip()
    rest = re.sub(r"^[:：،,]\s*", "", rest)
    return re.sub(r"^وَ\s*", "", rest)


def _tidy_space(text: str) -> str:
    text = re.sub(r"[ \t]{2,}", " ", text)
    text = re.sub(r"[ \t]+([،,.])", r"\1", text)
    text = re.sub(r"[ \t]+\n", "\n", text)
    return text.strip().rstrip("ـ ،,:")


def strip_istiadha(text: str) -> str:
    """Remove every "أعوذ بالله من الشيطان الرجيم" from a zekr.

    A parenthesized instruction such as "يقول: (أعوذ ...)، ويتفل" keeps the
    rest of the instruction and drops the label. A phrase opening a sentence
    takes that sentence with it, so the prayer-opening dua keeps its takbir
    and loses only the isti'adha sentence. A zekr that is nothing but the
    phrase becomes empty and is dropped by [apply_content_rules].
    """
    spans = _istiadha_spans(text)
    if not spans:
        return text
    for start, end in reversed(spans):
        cursor = start - 1
        while cursor >= 0 and text[cursor] in " \t":
            cursor -= 1
        if cursor >= 0 and text[cursor] == "(":
            closing = text.find(")", end)
            if closing >= 0:
                start, end = cursor, closing + 1
                while end < len(text) and text[end] in " \t،,":
                    end += 1
            text = text[:start] + text[end:]
            text = _strip_leading_label(text, "يقول")
            continue
        closing = len(text)
        for separator in (".", "؟", "!"):
            found = text.find(separator, end)
            if found >= 0:
                closing = min(closing, found + 1)
        text = text[:start] + text[closing:]
    return _tidy_space(text)


def strip_basmala(text: str) -> str:
    """Drop a line that is only "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ".

    Run this after [split_quls], which needs the three basmalas to locate the
    surah boundaries. A line that merely starts with the basmala keeps it.
    """
    lines = text.splitlines()
    kept = [line for line in lines if _normalize(line) != BASMALA_NORMALIZED]
    if len(kept) == len(lines):
        return text
    return "\n".join(kept).strip()


def _is_ayah_block(line: str) -> bool:
    stripped = line.strip()
    return (
        stripped.startswith("{")
        and stripped.endswith("}")
        or stripped.startswith("(")
        and stripped.endswith(")")
    )


def split_quls(text: str) -> list[str] | None:
    """Split one zekr holding Al-Ikhlas, Al-Falaq and An-Nas into three.

    Each part keeps the basmala of its surah. Text before the first surah (the
    sleep-adhkar instructions) stays on the first part and text after the last
    surah stays on the third part. Returns None for every other zekr.
    """
    normalized = _normalize(text)
    if not all(start in normalized for start in QUL_STARTS_NORMALIZED):
        return None

    lines = text.splitlines()
    basmalas = [
        index for index, line in enumerate(lines) if _normalize(line) == BASMALA_NORMALIZED
    ]
    if len(basmalas) != 3:
        return None

    blocks: list[list[str]] = []
    for start in basmalas:
        surah_end = next(
            (index for index in range(start + 1, len(lines)) if _is_ayah_block(lines[index])),
            None,
        )
        if surah_end is None:
            return None
        blocks.append(lines[start : surah_end + 1])

    prefix = lines[: basmalas[0]]
    suffix = lines[basmalas[2] + len(blocks[2]) :]
    return [
        "\n".join(prefix + blocks[0]).strip(),
        "\n".join(blocks[1]).strip(),
        "\n".join(blocks[2] + suffix).strip(),
    ]


def apply_content_rules(bundle: dict) -> dict:
    """Apply the app's editorial rules to a built bundle.

    Rules are idempotent: rebuilding from the source and re-running them on an
    already-processed bundle produce the same azkar.
    """
    chapters = []
    for chapter in bundle.get("chapters", []):
        azkar = []
        for zekr in chapter.get("azkar", []):
            text = strip_istiadha(zekr.get("arabicText", ""))
            if not text:
                continue
            parts = split_quls(text)
            if parts is None:
                text = strip_basmala(text)
                if not text:
                    continue
                zekr["arabicText"] = text
                azkar.append(zekr)
                continue
            for suffix, part in zip(("a", "b", "c"), parts):
                azkar.append(
                    {**zekr, "key": f"{zekr['key']}{suffix}", "arabicText": strip_basmala(part)}
                )
        if azkar:
            chapter["azkar"] = azkar
            chapters.append(chapter)
    bundle["chapters"] = chapters
    return bundle


MORNING_EVENING_ADDITIONS: dict[str, dict[str, dict]] = {
    "الصباح": {
        "025": {
            "arabicText": "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ",
            "repeatCount": 3,
            "sourceRef": (
                "من قالها حين يمسي ثلاث مرات لم تضره حمة تلك الليلة أخرجه أحمد "
                "2/ 290 والنسائي في عمل اليوم والليلة برقم 590 وابن السني برقم 68 "
                "وانظر: صحيح التّرمذي 3/ 187، وصحيح ابن ماجه 2/ 266 وتحفة الأخيار ص 45"
            ),
        },
        "026": {
            "arabicText": (
                "اللهم إني أعوذ بك من أن نشرك بك شيئا نعلمه، ونستغفرك لما لا نعلمه"
            ),
            "repeatCount": 3,
            "sourceRef": (
                "أحمد والطبراني في الكبير والأوسط، وحسّنه الألباني في صحيح "
                "الترغيب والترهيب 1/ 59"
            ),
        },
        "027": {
            "arabicText": (
                "اللهم إني أعوذ بك من الهم والحزن، وأعوذ بك من العجز والكسل، "
                "وأعوذ بك من الجبن والبخل، وأعوذ بك من غلبة الدين وقهر الرجال"
            ),
            "repeatCount": 3,
            "sourceRef": "أبو داود 2/ 651 برقم 1555، وضعّفه الألباني في ضعيف أبي داود",
        },
        "028": {
            "arabicText": (
                "أستغفر الله العظيم الذي لا إله إلا هو الحي القيوم وأتوب إليه"
            ),
            "repeatCount": 3,
            "sourceRef": (
                "أخرجه أبو داود 2/ 85 والتّرمذي 5/ 569 والحاكم وصحّحه ووافقه "
                "الذهبي 1/ 511 وصحّحه الألباني. انظر صحيح الترمذي 3/ 182"
            ),
        },
        "029": {
            "arabicText": "يا رب لك الحمد كما ينبغي لجلال وجهك وعظيم سلطانك",
            "repeatCount": 3,
            "sourceRef": "ابن ماجه 4/ 712 برقم 3801، وضعّفه الألباني في ضعيف سنن ابن ماجه",
        },
        "030": {
            "arabicText": (
                "اللهم أنت ربي لا إله إلا أنت، عليك توكلت، وأنت رب العرش الكريم، "
                "ما شاء الله كان، وما لم يشأ لم يكن، ولا حول ولا قوة إلا بالله "
                "العلي العظيم، أعلم أن الله على كل شيء قدير، وأن الله قد أحاط "
                "بكل شيء علما، اللهم إني أعوذ بك من شر نفسي، ومن شر كل دابة "
                "أنت آخذ بناصيتها، إن ربي على صراط مستقيم"
            ),
            "repeatCount": 1,
            "sourceRef": (
                "الطبراني في الدعاء 1/ 128 برقم 343، والديلمي عن أبي الدرداء، "
                "وفي إسناده الأغلب بن تميم وهو ضعيف"
            ),
        },
    },
    "المساء": {
        "023": {
            "arabicText": (
                "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ عَدَدَ خَلْقِهِ وَرِضَا نَفْسِهِ "
                "وَزِنَةَ عَرْشِهِ وَمِدَادَ كَلِمَاتِهِ"
            ),
            "repeatCount": 3,
            "sourceRef": "مسلم 4/ 2090",
        },
        "024": {
            "arabicText": (
                "اللهم إني أعوذ بك من أن نشرك بك شيئا نعلمه، ونستغفرك لما لا نعلمه"
            ),
            "repeatCount": 3,
            "sourceRef": (
                "أحمد والطبراني في الكبير والأوسط، وحسّنه الألباني في صحيح "
                "الترغيب والترهيب 1/ 59"
            ),
        },
        "025": {
            "arabicText": (
                "اللهم إني أعوذ بك من الهم والحزن، وأعوذ بك من العجز والكسل، "
                "وأعوذ بك من الجبن والبخل، وأعوذ بك من غلبة الدين وقهر الرجال"
            ),
            "repeatCount": 3,
            "sourceRef": "أبو داود 2/ 651 برقم 1555، وضعّفه الألباني في ضعيف أبي داود",
        },
        "026": {
            "arabicText": (
                "أستغفر الله العظيم الذي لا إله إلا هو الحي القيوم وأتوب إليه"
            ),
            "repeatCount": 3,
            "sourceRef": (
                "أخرجه أبو داود 2/ 85 والتّرمذي 5/ 569 والحاكم وصحّحه ووافقه "
                "الذهبي 1/ 511 وصحّحه الألباني. انظر صحيح الترمذي 3/ 182"
            ),
        },
        "027": {
            "arabicText": "يا رب لك الحمد كما ينبغي لجلال وجهك وعظيم سلطانك",
            "repeatCount": 3,
            "sourceRef": "ابن ماجه 4/ 712 برقم 3801، وضعّفه الألباني في ضعيف سنن ابن ماجه",
        },
        "028": {
            "arabicText": (
                "اللهم أنت ربي لا إله إلا أنت، عليك توكلت، وأنت رب العرش الكريم، "
                "ما شاء الله كان، وما لم يشأ لم يكن، ولا حول ولا قوة إلا بالله "
                "العلي العظيم، أعلم أن الله على كل شيء قدير، وأن الله قد أحاط "
                "بكل شيء علما، اللهم إني أعوذ بك من شر نفسي، ومن شر كل دابة "
                "أنت آخذ بناصيتها، إن ربي على صراط مستقيم"
            ),
            "repeatCount": 1,
            "sourceRef": (
                "الطبراني في الدعاء 1/ 128 برقم 343، والديلمي عن أبي الدرداء، "
                "وفي إسناده الأغلب بن تميم وهو ضعيف"
            ),
        },
    },
}

# Added adhkar that reuse the exact bundled text of another chapter entry.
MORNING_EVENING_COPIES: dict[str, dict[str, str]] = {
    "المساء": {"031": "ch029-003"},
}

MORNING_EVENING_ORDER: dict[str, list[str]] = {
    "الصباح": [
        "002", "003a", "003b", "003c", "004", "006", "014", "007", "008",
        "010", "013", "005", "017", "021", "009", "011", "015", "016", "012",
        "025", "024", "026", "027", "028", "029", "019", "030", "018",
        "001", "020", "022", "023",
    ],
    "المساء": [
        "002", "003a", "003b", "003c", "031", "004", "006", "014", "007", "008",
        "010", "013", "005", "017", "023", "009", "011", "015", "016", "012",
        "021", "022", "024", "025", "026", "027", "019", "028", "018",
        "001", "020",
    ],
}


def apply_morning_evening_arrangement(bundle: dict) -> dict:
    """Apply the requested morning/evening card order and added adhkar."""
    by_key = {
        zekr["key"]: zekr
        for chapter in bundle.get("chapters", [])
        for zekr in chapter.get("azkar", [])
    }
    for keyword, suffix_order in MORNING_EVENING_ORDER.items():
        chapter = next(
            (
                item
                for item in bundle.get("chapters", [])
                if keyword in _normalize(item.get("title", ""))
            ),
            None,
        )
        if chapter is None:
            continue
        prefix = chapter["key"]
        by_suffix = {
            zekr["key"][len(prefix) + 1:]: zekr
            for zekr in chapter.get("azkar", [])
            if zekr.get("key", "").startswith(prefix + "-")
        }
        for suffix, payload in MORNING_EVENING_ADDITIONS[keyword].items():
            by_suffix.setdefault(suffix, {**payload, "key": f"{prefix}-{suffix}"})
        for suffix, source_key in MORNING_EVENING_COPIES.get(keyword, {}).items():
            source = by_key.get(source_key)
            if source is not None:
                by_suffix.setdefault(suffix, {**source, "key": f"{prefix}-{suffix}"})
        chapter["azkar"] = [
            by_suffix[suffix] for suffix in suffix_order if suffix in by_suffix
        ]
        # Keep any unexpected upstream entries instead of dropping them.
        ordered = set(suffix_order)
        chapter["azkar"].extend(
            zekr
            for suffix, zekr in by_suffix.items()
            if suffix not in ordered
        )
    return bundle


def build(document: dict) -> dict:
    chapters = []
    for chapter_index, (title, chapter) in enumerate(document.items(), start=1):
        azkar = []
        for zekr_index, entry in enumerate(chapter.get("Adhkar", []), start=1):
            text = (entry.get("Text") or "").strip()
            if not text:
                continue
            reference = (entry.get("Reference") or "").strip()
            count = entry.get("Count")
            if not isinstance(count, int) or not 1 <= count <= 1000:
                count = 1
            azkar.append(
                {
                    "key": f"ch{chapter_index:03d}-{zekr_index:03d}",
                    "arabicText": text,
                    "repeatCount": count,
                    "sourceRef": reference or "حصن المسلم",
                }
            )
        if azkar:
            chapters.append(
                {
                    "key": f"ch{chapter_index:03d}",
                    "title": title.strip(),
                    "azkar": azkar,
                }
            )
    bundle = {
        "formatVersion": 1,
        "book": {
            "key": "hisn_al_muslim",
            "title": "حصن المسلم",
            "author": "سعيد بن علي بن وهف القحطاني",
            "description": "أذكار وأدعية متنوعة من كتاب حصن المسلم، مرتبة حسب مواضعها.",
            "language": "ar",
            "sourceName": SOURCE_NAME,
            "sourceUrl": SOURCE_URL,
            "sourceCommit": SOURCE_COMMIT,
            "license": LICENSE,
            "licenseUrl": LICENSE_URL,
            "retrievedAt": RETRIEVED_AT,
            "reviewStatus": "unreviewed",
            "reviewNotes": (
                "Machine-converted from the MIT dataset; not reviewed by a "
                "qualified reviewer. Release use requires review sign-off."
            ),
            "contentVersion": 5,
        },
        "chapters": chapters,
    }
    return apply_morning_evening_arrangement(apply_content_rules(bundle))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    raw = args.source.read_bytes()
    document = json.loads(raw)
    bundle = build(document)
    bundle["book"]["sourceFileSha256"] = hashlib.sha256(raw).hexdigest()

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(bundle, ensure_ascii=False, indent=1) + "\n",
        encoding="utf-8",
    )
    print(
        f"Wrote {args.output} "
        f"({len(bundle['chapters'])} chapters, "
        f"{sum(len(c['azkar']) for c in bundle['chapters'])} azkar)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
