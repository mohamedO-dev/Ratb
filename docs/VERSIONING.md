# Versioning and releases

## Scheme

Sabbeh uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html) —
`MAJOR.MINOR.PATCH` — in the `0.x` line until the first store release:

- **MAJOR** — reserved for the first public release and for incompatible data
  format or settings changes after it.
- **MINOR** — new user-facing functionality (a feature, a new screen, a new
  engine).
- **PATCH** — fixes and documentation-only work with no behavior change.

Both values live in `app/build.gradle.kts`, in `defaultConfig`:

```kotlin
versionCode = 200      // 0.2.0
versionName = "0.2.0"
```

`versionCode` is derived from `versionName` so the two cannot drift:

```
versionCode = major * 10000 + minor * 100 + patch
```

| versionName | versionCode |
|---|---|
| `0.1.0` | `100` |
| `0.2.0` | `200` |
| `0.2.1` | `201` |
| `1.0.0` | `10000` |

The scaffold shipped as `0.1.0` with `versionCode = 1` before this formula
existed; every version since `0.2.0` uses the formula, and Google Play only
requires the code to keep increasing.

## Changelog

Every version gets an entry in [`CHANGELOG.md`](../CHANGELOG.md), grouped under
Added / Changed / Fixed / Removed, with the release date. Unreleased work stays
under `## [Unreleased]` and moves into its version heading when the release is
cut.

## Git tags

Releases are annotated tags named `v<versionName>` on the commit that bumps the
version, for example `v0.2.0`. The tag message repeats the changelog heading so
`git tag -n` and the GitHub release page show the summary.

## Cutting a version

1. Move `## [Unreleased]` entries in `CHANGELOG.md` under the new version
   heading with today's date, and add the comparison links.
2. Set `versionCode` and `versionName` in `app/build.gradle.kts` using the
   formula above.
3. Run the gates in [`RELEASE_CHECKLIST.md`](RELEASE_CHECKLIST.md); at minimum
   `./gradlew test ktlintCheck detekt lintDebug :app:assembleDebug`.
4. Commit as `chore(release): v<versionName>` with the changelog and version
   bump together, then tag:

   ```bash
   git tag -a v0.2.0 -m "0.2.0"
   ```

5. Build the artifacts. Debug APKs are signed with the debug key and are what
   testers install; release APKs stay unsigned in the checked-in build until a
   keystore is configured outside the repo.
6. Push the commit and the tag only when publishing
   (`git push origin main --follow-tags`).

This repository does not push or publish as part of a normal change; tagging is
local until someone publishes it deliberately.
