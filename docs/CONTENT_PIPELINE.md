# Content pipeline and review gate

## Current state

**No azkar text is bundled in M1.** The app ships without a content database;
the loader and importers arrive in M2. This is deliberate: the project must not
invent or release religious text without a verified source and qualified review.

Candidate source under evaluation:

- Repository: <https://github.com/asellam/HisnElMuslim>
- Declared license: MIT (`LICENSE.md` in that repository)
- Contents: 133 chapters, per-zekr repeat counts and references
- Audio URLs in the upstream project are **not** included
- Status: **not approved for release**; checksum, attribution, and qualified
  review are still required

## Non-negotiable gate

Before any text is moved into `app/src/main/assets/`:

1. Pin the exact upstream commit and file checksum.
2. Verify the license permits redistribution and record the license text.
3. Run `tools/validate_content.py --require-approved` successfully.
4. Obtain review by a qualified person who confirms attribution and text
   accuracy.
5. Record reviewer identity/qualification, review date, source commit, checksum,
   and any corrections in a content manifest.
6. Keep a report-a-content-error path in the app.
7. Never update bundled content silently; preserve progress and show a content
   update notice.

If review cannot be completed, release with the importer plus a clearly labelled
sample only, as stated in [`PLAN.md`](../PLAN.md).

## Candidate JSON shape

The M2 importer will accept a normalized JSON document with this shape:

```json
{
  "formatVersion": 1,
  "book": {
    "key": "stable-book-key",
    "title": "BOOK TITLE FROM SOURCE",
    "author": "AUTHOR FROM SOURCE",
    "language": "ar",
    "sourceName": "SOURCE NAME",
    "sourceUrl": "https://example.invalid/source",
    "license": "LICENSE NAME",
    "licenseUrl": "https://example.invalid/license",
    "retrievedAt": "2026-11-19",
    "reviewStatus": "unreviewed"
  },
  "chapters": [
    {
      "key": "stable-chapter-key",
      "title": "CHAPTER TITLE FROM SOURCE",
      "azkar": [
        {
          "key": "stable-zekr-key",
          "arabicText": "TEXT COPIED FROM THE VERIFIED SOURCE, NOT TYPED FROM MEMORY",
          "repeatCount": 1,
          "sourceRef": "REFERENCE FROM SOURCE"
        }
      ]
    }
  ]
}
```

`reviewStatus` must be one of `unreviewed`, `in_review`, or `approved`. Release
bundles require `approved` and the validator's `--require-approved` flag.

## Validator

```bash
python3 tools/validate_content.py content/incoming/candidate.json
python3 tools/validate_content.py --require-approved content/incoming/candidate.json
```

The validator checks required fields, stable/unique keys, Arabic-script content,
repeat-count bounds, duplicate keys, and review status. It prints the file's
SHA-256 and a chapter/zekr summary. It does not prove textual accuracy; that is
the reviewer's job.

## Pending M2 work

- Add the transaction-based seed loader and content-version handling.
- Add the JSON importer, TXT/CSV parsers, preview/validation, and provenance
  columns.
- Add the content manifest with source commit, checksum, reviewer, and review
  date.
- Add a labelled sample if the full bundled book cannot pass the gate.
