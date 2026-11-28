# Content pipeline and review gate

## Current state

- The importer, preview/validation flow, transactional writer, search, and
  repository layer are implemented.
- The full **Hisn al-Muslim bundle (132 chapters, 309 azkar)** ships in
  `data/src/main/assets/content/` and is seeded once at startup as a read-only
  book (`bundledKey = hisn_al_muslim`). Provenance, checksums, and attribution
  are in [`CONTENT_MANIFEST.md`](CONTENT_MANIFEST.md).
- Bundling was an explicit product decision to make the Azkar section usable;
  it does **not** satisfy the review gate below. The text is still
  `reviewStatus: unreviewed`.
- The category grid reads the chapter titles, the category screen shows each
  zekr with its repeat count and hadith reference, and tapping a card counts
  the repetitions locally.
- There is no content-update UI. The seed loader creates the book when its
  `bundledKey` is absent and refreshes it in place when the asset's
  `contentVersion` is newer than the stored one; azkar are matched by source key
  so their ids and reading progress survive. It also removes the older
  three-zekr debug sample if found.

Source:

- Repository: <https://github.com/asellam/HisnElMuslim> (MIT)
- Upstream commit:
  `872764ca013116c905f7fc9c3dc972c27cd37d4a`
- `hisn.json` SHA-256:
  `b30a448ef40184b0422c40bd3c372bf2b25bfb5b0539fd3699e6b4fba9459d80`
- Contents: 132 chapters, per-zekr repeat counts and references
- Audio URLs in the upstream project are **not** included
- Status: **not approved for release**; qualified review is still required

## Non-negotiable gate

Before any text is moved into a **release** asset set (for example
`data/src/main/assets/` or `app/src/main/assets/`):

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

The M2 importer accepts a normalized JSON document with this shape (see
[`IMPORT_FORMATS.md`](IMPORT_FORMATS.md) for all accepted aliases and the CSV/TXT
formats):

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

## Implemented in M2

- JSON/TXT/CSV import with preview, structural validation, warnings, and
  transactional writes.
- Arabic normalization shadow columns for books and azkar, including
  translation/category search text; escaped `LIKE` queries.
- Book/zekr CRUD, reorder, delete confirmation, read-only handling for bundled
  books, and an error-report action.
- `BundledContentSeeder` with `bundledKey` guard and debug-only sample asset.
- Provenance manifest with source commit, both checksums, license copy, and
  review status.

## Still gated / future

- Full-book release content, reviewer sign-off, and a release manifest.
- Content-version update UI that preserves progress and shows a notice.
- Optional content replacement via user import (not implemented).
- Automated checking that release assets contain no unapproved text.
