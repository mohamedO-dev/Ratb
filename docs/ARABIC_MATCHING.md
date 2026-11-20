# Arabic matching

M4 implements `ArabicTextMatcher` in `:core:arabic`. It is pure Kotlin/JVM code:
no Android APIs, no clock, no randomness, and no I/O. The same inputs and
configuration always produce the same alignment and score.

## API

```kotlin
val matcher = ArabicTextMatcher()
val result = matcher.match(
    expectedText = "الحمد لله رب العالمين",
    transcriptText = "الحمد لله"
)

println(result.score)       // 50
println(result.grade)       // RecallGrade.AGAIN
println(result.passed)      // false
result.alignment.forEach { word ->
    println("${word.expected?.display} -> ${word.status}")
}
```

The main result contains normalized token lists, alignment rows, counts, score,
`passed`, and a `RecallGrade`. Each `ArabicToken` carries:

- `index` — position in the normalized token list;
- `sourceIndex` — position in the whitespace-separated source text (used by the
  UI to mark the original displayed word);
- `display` — original word when no NFKC expansion occurred, otherwise the
  normalized expansion;
- `normalized` — the comparison form.

A high- or near-similarity pair has both `expected` and `actual` set. A missing
word has only `expected`; an extra word has only `actual`. A low-similarity
substitution is emitted as two rows sharing one `alignmentIndex`, one `MISSED`
expected word and one `EXTRA` transcript word. This keeps score accounting and
per-word UI feedback unambiguous.

## Normalization

The default pipeline, shared with search shadow columns:

1. Unicode **NFKC** (presentation forms and ligatures expand; for example ﷺ
   becomes `صلى الله عليه وسلم`).
2. Lowercase with `Locale.ROOT`.
3. Remove tashkeel, Quranic annotation marks, superscript alef, and tatweel.
4. Fold Arabic-Indic and Persian digits to ASCII.
5. Unify `أ إ آ ٱ` → `ا`, `ى ی` → `ي`, `ة` → `ه`, `ؤ` → `و`, `ئ` → `ي`,
   and Persian `ک` → `ك`.
6. Drop punctuation/symbols, collapse whitespace, and trim.

`ArabicNormalizationOptions` controls two optional choices:

- `unifyTaMarbuta` (default `true`, matching search); set to `false` to keep
  `ة` distinct for engines or users who need that.
- `removeStandaloneHamza` (default `false`); set to `true` to drop bare `ء`.

`ArabicNormalizer.normalizeForMatching` and `normalizeForSearch` are guaranteed
to produce the same output with default options. `ArabicNormalizerTest` verifies
that parity. Display-only tashkeel stripping remains a separate function
(`ArabicTextFormatter`) and never changes stored text.

## Alignment

Tokenization splits on Unicode whitespace after source chunks are normalized.
Needleman–Wunsch global alignment then runs on the normalized token strings:

- substitution cost = `1 − normalizedLevenshteinSimilarity`;
- insertion and deletion cost = `1.0`;
- costs are scaled to integers internally for stable comparisons;
- ties prefer diagonal, then deletion, then insertion during traceback.

Character similarity is `1 − levenshteinDistance / max(lengths)`. Equal strings
score `1.0`; an empty pair scores `1.0`, and one empty side scores `0.0`.

Word status:

| Status | Rule |
|---|---|
| `MATCHED` | similarity ≥ `matchThreshold` (default 0.85) |
| `NEAR_MATCH` | similarity ≥ `nearMatchThreshold` (default 0.60) |
| `MISSED` | expected word absent or below near threshold |
| `EXTRA` | transcript word absent or below near threshold |

The matcher is order-sensitive. Reordering words is treated as missed/extra
words rather than an order-insensitive bag-of-words match.

## Score and grades

For a non-empty expected text:

```text
weighted = matchedCount + nearMatchCredit × nearMatchCount
score    = round(100 × weighted / expectedCount
                 − min(maxExtraWordPenalty, extraWordPenalty × extraCount))
```

The result is clamped to `0..100`. Defaults are a near-match credit of `0.7`, an
extra-word penalty of `2`, and an extra-word penalty cap of `10`.

Empty expected text, empty transcript, and empty input all produce score `0`.
Passing requires non-empty expected **and** transcript text, plus
`score >= passThreshold` (default 85). A low-similarity substitution contributes
both a missed expected word and an extra transcript word, so the explicit
penalty applies.

Grades use `GradeThresholds`:

| Grade | Default |
|---|---|
| `AGAIN` | score < 60 |
| `HARD` | 60–79 |
| `GOOD` | 80–94 |
| `EASY` | 95–100 |

Both pass and grade thresholds are configurable through `MatcherConfig`. The
default pass threshold is deliberately stricter than the default `GOOD` floor:
an `82` is `GOOD` for scheduling but not a visible pass. The UI in M6 will show
both values rather than hiding the distinction.

Examples from the test suite:

- tashkeel/punctuation variants with the same normalized words → `100`, passed;
- one near word out of two → `85`, passed, `GOOD`;
- 82 matched words out of 100 → `82`, not passed, `GOOD`;
- 2 matched + 2 missing → `50`;
- 1 matched + 1 low-similarity substitution → `48`;
- 1 matched + 6 extras → `90` after the extra penalty cap;
- reordered two-word phrase → `0` (order matters).

## Configuration and validation

`MatcherConfig` exposes pass threshold, match/near thresholds, near credit,
extra penalty/cap, grade thresholds, and normalization options. Construction
rejects:

- scores outside `0..100`;
- match/near similarities outside `0.0..1.0`;
- near threshold greater than match threshold;
- negative penalties or an invalid near credit;
- grade thresholds outside `0..100` or out of order.

## Performance and limits

Alignment is `O(expectedWords × transcriptWords)` time and memory for the cost
table plus a similarity matrix. Typical azkar are short; a 300-word zekr is
covered by tests. The matcher has no phonetic/root-aware matching and does not
consume ASR confidence yet; those are M5/M6 concerns.

## Verification

`:core:arabic` contains 44 JVM tests covering normalization, tokenization,
similarity, alignment, scoring, grade boundaries, config validation, search
parity, ligatures, seeded randomized cases, and deterministic repeats. JaCoCo
reports **199/199 branches (100%)**, above the 90% matcher target. Coverage is
opt-in so the normal test path works offline:

```bash
./gradlew :core:arabic:test -Pcoverage :core:arabic:jacocoTestCoverageVerification
```

The report is written to
`core/arabic/build/reports/jacoco/test/html/index.html`. CI enables `-Pcoverage`
and enforces the branch limit.
