# Import formats

Sabbeh imports user-owned azkar from three plain-text formats. Import is
offline, two-step, and transactional:

1. The app reads the selected file and builds an `ImportPreview` with parsed
   metadata, azkar, warnings, and validation errors.
2. Nothing is written until the user confirms. A failed import writes no books
   or azkar.

The parser lives in
`data/src/main/java/com/sabbeh/data/importer/ContentParser.kt`; the
transactional write lives in `ContentWriter.kt`. Unit tests are in
`data/src/test/java/com/sabbeh/data/importer/ContentParserTest.kt`, and the
Room integration test is in
`data/src/androidTest/java/com/sabbeh/data/importer/ImportRepositoryTest.kt`.

## Common rules

- Maximum input size: **2,000,000 characters** after BOM removal.
- At least one Arabic-script character (Unicode `U+0600..U+06FF`) is required in
  every zekr's `arabicText`.
- `repeatCount` must be between **1 and 1000**; omitted values default to `1`.
- A book title is required. Formats that cannot carry one use the file name
  without its extension, or the localized “Imported book” fallback.
- File extensions are case-insensitive (`.json`, `.txt`/`.text`, `.csv`). If the
  extension is unknown but the content starts with `{`, JSON is used; otherwise
  the file is rejected.
- Missing references and missing chapter titles produce preview warnings, not
  hard failures.
- The importer never evaluates or invents religious text. It stores exactly what
  the file contains.

## JSON

Preferred format. The canonical shape is described by
[`import-schema.json`](import-schema.json); the importer also accepts the
aliases listed below and the same provenance-oriented shape used by the content
gate:

```json
{
  "formatVersion": 1,
  "book": {
    "key": "optional-stable-book-key",
    "title": "BOOK TITLE FROM SOURCE",
    "author": "AUTHOR FROM SOURCE",
    "description": "OPTIONAL DESCRIPTION",
    "language": "ar",
    "sourceName": "SOURCE NAME",
    "sourceUrl": "https://example.invalid/source",
    "license": "LICENSE NAME",
    "licenseUrl": "https://example.invalid/license",
    "retrievedAt": "2026-11-19",
    "reviewStatus": "unreviewed",
    "contentVersion": 1
  },
  "chapters": [
    {
      "key": "optional-stable-chapter-key",
      "title": "CHAPTER TITLE FROM SOURCE",
      "azkar": [
        {
          "key": "optional-stable-zekr-key",
          "arabicText": "TEXT COPIED FROM THE VERIFIED SOURCE",
          "translation": "OPTIONAL TRANSLATION",
          "explanation": "OPTIONAL EXPLANATION",
          "sourceRef": "REFERENCE FROM SOURCE",
          "repeatCount": 1,
          "category": "OPTIONAL CATEGORY"
        }
      ]
    }
  ]
}
```

Accepted alternatives:

- Instead of `chapters`, the root may contain a flat `azkar` array.
- A zekr may use `text` instead of `arabicText`.
- A zekr may use `reference` instead of `sourceRef`.
- A zekr may use `count` instead of `repeatCount`.
- A zekr may use `key` instead of `sourceKey`.
- A chapter title becomes the default `category` for its azkar.
- On the root object, `title` is accepted when `book.title` is absent.

Fields that are not recognized are ignored. Duplicate zekr keys in one file are
rejected. `book.key` is not used as the `bundledKey` for user imports; imported
books are always user-owned and editable.

## TXT

TXT is intentionally simple:

```text
# Optional book title

First zekr text.

Second zekr text,
including a second line in the same zekr.
```

- If the first non-blank line starts with `# `, the rest of that line becomes
  the book title.
- The remaining body is split on blank lines. Each non-empty block is one zekr.
- Line breaks inside a block are preserved.
- Each block must contain Arabic script, otherwise the preview fails with a
  block number.
- The source reference for every imported zekr is set to the file name.
- The displayed category is left empty.

## CSV

CSV requires a header row. The only required column is `arabic_text`.

```csv
arabic_text,translation,source_ref,repeat_count,category
"سُبْحَانَ اللَّهِ، وَبِحَمْدِهِ","Glory be to Allah","Tafsir/reference",3,تسبيح
```

Supported headers:

| Header | Required | Meaning |
|---|---|---|
| `arabic_text` | yes | Zekr text; must contain Arabic script |
| `translation` | no | Translation shown below the Arabic text |
| `source_ref` | no | Reference; missing values produce a warning |
| `repeat_count` | no | Integer 1–1000; absent or empty means 1 |
| `category` | no | Category/chapter label |

CSV parsing supports quoted fields, embedded commas, embedded newlines, and
doubled quotes (`""`) inside quoted fields. Rows where every field is blank are
skipped. The book title comes from the file name; CSV has no title column in M2.

## Validation feedback

The preview screen lists warnings and errors before confirm:

- Hard errors: empty file, too large, unsupported format, malformed JSON/CSV,
  missing title, no azkar, missing Arabic text, invalid repeat count, duplicate
  key.
- Warnings: missing source reference, chapter without a title, flattened nested
  structure.

Validation is structural. It does not prove textual accuracy, religious
correctness, or licensing. Those remain content-pipeline responsibilities; see
[`CONTENT_PIPELINE.md`](CONTENT_PIPELINE.md).
