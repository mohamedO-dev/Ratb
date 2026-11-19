# Bundled content manifest

This file records the exact provenance of the small debug-only Hisn al-Muslim
sample. It is not a release approval. The full book remains gated on qualified
review.

## Source

| Field | Value |
|---|---|
| Dataset | [`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) |
| Dataset author | Abdellah SELLAM |
| Upstream commit | `872764ca013116c905f7fc9c3dc972c27cd37d4a` |
| Source file | `hisn.json` |
| Source file SHA-256 | `b30a448ef40184b0422c40bd3c372bf2b25bfb5b0539fd3699e6b4fba9459d80` |
| License | MIT (`LICENSE.md` upstream) |
| Upstream license copy | `data/src/debug/assets/content/hisn_al_muslim_sample.LICENSE.txt` |
| Original book attribution | سعيد بن علي بن وهف القحطاني, as stated in the dataset README |
| Retrieval date | 2026-11-19 |
| Error-report URL | <https://github.com/asellam/HisnElMuslim/issues/new> |

The upstream README states that the compiler transcribed the printed book and
cross-checked the text against an online copy. This manifest records that claim;
it does not independently certify textual accuracy.

## Sample scope

The sample contains **3 azkar in 2 chapters**, copied verbatim:

1. `أَذْكَارُ الِاسْتِيقَاظِ مِنَ النَّوْمِ` — first 2 entries.
2. `دُعَاءُ لُبْسِ الثَّوْبِ` — first entry.

Source keys are assigned by the app for stable identity:

- `awakening-1`, `awakening-2`
- `clothing-1`

The book title (`حصن المسلم — عينة للمراجعة`), description, and key
(`hisn_al_muslim_sample`) are app-authored metadata, not text claimed to be from
the printed book.

## Files

| File | SHA-256 |
|---|---|
| `data/src/debug/assets/content/hisn_al_muslim_sample.json` | `30c1582225f1c31669f452a9b32046112dc5ab1820222503e32e540aed1b0993` |
| `data/src/debug/assets/content/hisn_al_muslim_sample.LICENSE.txt` | `65b11add3112689b4a61aa53fb127705522c19eb1a809556a67410e2a335ef00` |

The JSON passes the structural validator:

```bash
python3 tools/validate_content.py \
  data/src/debug/assets/content/hisn_al_muslim_sample.json
```

It intentionally reports `reviewStatus: "unreviewed"`. Running the validator
with `--require-approved` fails, as it must.

## Review and release status

- Qualified content review: **not completed**.
- Reviewer identity/qualification: **none recorded**.
- Release status: **not approved for release**.
- Placement: **debug source set only**
  (`data/src/debug/assets/`). Verified by inspecting both APKs: the debug APK
  contains `assets/content/hisn_al_muslim_sample.json`; the release APK contains
  no `assets/content/` sample.
- Debug builds seed it once at startup when no book with
  `bundledKey = hisn_al_muslim_sample` exists.
- The app labels the book as a bundled, read-only sample, records MIT
  attribution and source links in its source note, and links to the upstream
  issue tracker for content errors.

The full Hisn al-Muslim text is **not** bundled. A release may include it only
after the gate in [`CONTENT_PIPELINE.md`](CONTENT_PIPELINE.md) passes, including
a qualified reviewer's sign-off and an approved `reviewStatus` in the generated
manifest.

## Update strategy

Bundled content updates are not implemented as silent replacements:

- Books are matched by `bundledKey`; individual azkar carry stable `sourceKey`
  values.
- A future update must preserve user progress and review history.
- Updates must be offered to the user with a content-version notice, not applied
  silently.
- The sample's `contentVersion` is `1`; the seed loader only runs when the book
  is absent. M2 does not overwrite an existing sample.
