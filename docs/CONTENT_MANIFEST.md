# Bundled content manifest

This file records the exact provenance of the bundled Hisn al-Muslim book. It is
not a release approval: the text is machine-converted and **not reviewed by a
qualified reviewer**.

## Source

| Field | Value |
|---|---|
| Dataset | [`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) |
| Dataset author | Abdellah SELLAM |
| Upstream commit | `872764ca013116c905f7fc9c3dc972c27cd37d4a` |
| Source file | `hisn.json` |
| Source file SHA-256 | `b30a448ef40184b0422c40bd3c372bf2b25bfb5b0539fd3699e6b4fba9459d80` |
| License | MIT (`LICENSE.md` upstream) |
| License copy | `data/src/main/assets/content/hisn_al_muslim.LICENSE.txt` |
| Original book attribution | سعيد بن علي بن وهف القحطاني, as stated in the dataset README |
| Retrieval date | 2026-11-25 |
| Error-report URL | <https://github.com/asellam/HisnElMuslim/issues/new> |

The upstream README states that the compiler transcribed the printed book and
cross-checked the text against an online copy. This manifest records that claim;
it does not independently certify textual accuracy.

## Bundle scope

- **132 chapters, 322 azkar**. The morning (`ch027`) and evening (`ch028`)
  chapters are ordered to match a reference arrangement, and six adhkar were
  added to each from that reference. The evening chapter also repeats the last
  two verses of Surat Al-Baqarah (`ch028-031`), copied verbatim from the sleep
  adhkar (`ch029-003`) with its reference. The remaining chapters keep upstream
  order.
- Each zekr keeps the dataset text, repeat count, and hadith reference; existing
  zekr text was not changed or removed by the morning/evening reorder.
- Editorial rules applied by `tools/build_hisn_bundle.py`:
  - Every occurrence of `أعوذ بالله من الشيطان الرجيم` is removed. A
    parenthesized instruction keeps its remaining text (`ch043-001` becomes
    "يتفل على يساره"), the prayer-opening dua keeps its takbir and loses only
    the isti'adha sentence, and a zekr that is nothing but the phrase is
    dropped together with its now-empty chapter (`ch083`, the anger dua).
  - Entries combining Al-Ikhlas, Al-Falaq, and An-Nas are split into one zekr
    per surah (keys `ch025-005a`…, `ch027-003a`…, `ch028-003a`…,
    `ch029-001a`…). Each part keeps its repeat count and reference; the
    sleep-adhkar instructions stay on the first and last part.
  - A line that is only `بسم الله الرحمن الرحيم` is removed after splitting, so
    the surah zekrs start at `قل …`. A line that merely begins with the basmala
    keeps it.
- Chapter titles are used verbatim as the zekr category, so the app's category
  grid mirrors the book's chapters.
- Upstream chapter audio URLs are **not** bundled; audio licensing is separate.
- Chapter keys are app-generated (`ch001`…) and zekr keys are `ch001-001`…, used
  for stable identity in future content updates.
- `arabicText` is stored verbatim apart from trimming surrounding whitespace
  and the editorial rules above.

## Files

| File | SHA-256 |
|---|---|
| `data/src/main/assets/content/hisn_al_muslim.json` | `e7186e6f526f2ab1de59d268ee6e95ba90814845e1508658aee075b9c644e2bf` |
| `data/src/main/assets/content/hisn_al_muslim.LICENSE.txt` | `65b11add3112689b4a61aa53fb127705522c19eb1a809556a67410e2a335ef00` |

Rebuild command:

```bash
python3 tools/build_hisn_bundle.py hisn.json \
  data/src/main/assets/content/hisn_al_muslim.json
python3 tools/validate_content.py \
  data/src/main/assets/content/hisn_al_muslim.json
```

The JSON passes the structural validator and reports
`reviewStatus: "unreviewed"`. Running the validator with `--require-approved`
fails, as it must.

## Review and release status

- Qualified content review: **not completed**.
- Reviewer identity/qualification: **none recorded**.
- Release status: **not approved for release**.
- Placement: **main source set** (`data/src/main/assets/`), so both debug and
  release builds include the bundle and both seed it at startup when no book
  with `bundledKey = hisn_al_muslim` exists.
- This placement follows an explicit product request to ship a usable azkar
  library; it does not satisfy the content gate in
  [`CONTENT_PIPELINE.md`](CONTENT_PIPELINE.md). Publishing a release still
  requires review sign-off, or removing the asset from the release source set.
- The app labels the book as bundled and read-only, records MIT attribution and
  source links in its source note, and links to the upstream issue tracker for
  content errors.

## Update strategy

- Books are matched by `bundledKey`; zekr keys are stable across content
  updates.
- The seed loader only runs when the book is absent and never overwrites user
  progress. A content update must preserve progress and be offered with a
  content-version notice, not applied silently.
- `contentVersion` is `5`.
