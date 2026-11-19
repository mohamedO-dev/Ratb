# Azkar content workspace

This directory is for candidate content that is **not yet approved** for
bundling. No azkar text is committed in Milestone 1.

Recommended layout:

```text
content/
  README.md
  incoming/          # local candidate files; ignored by git
  manifests/         # approved provenance/review records, if needed
```

Workflow (see [`../docs/CONTENT_PIPELINE.md`](../docs/CONTENT_PIPELINE.md)):

1. Copy the candidate into `content/incoming/` (do not commit it yet).
2. Run `python3 tools/validate_content.py --require-approved <file>`.
3. Verify the source, license, checksum, attribution, and qualified review.
4. Add only the approved asset plus its manifest to the app in M2.
5. Never type azkar from memory or update bundled text silently.
