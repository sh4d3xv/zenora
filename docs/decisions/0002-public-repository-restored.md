# ADR-002: Public repository restored

## Status
Accepted

## Date
2026-12-11

## Context

ADR-001 made `sh4d3xv/zenora` private after a request for a closed-source APK.
The owner then asked to publish the source again. Nothing in the code or the
licensing analysis from ADR-001 changed; only the distribution choice did.

Making the repository private also deleted the GitHub Pages site, because Pages
for private repositories is not available on the current plan. The public
dashboard URL started returning 404.

## Decision

1. The repository is **public** again, still under **GPL-3.0**.
2. GitHub Pages is re-created with `build_type=workflow` so the existing
   `deploy.yml` publishes `docs/` to `https://sh4d3xv.github.io/zenora/`.
3. ADR-001 stays in the record but its visibility decision is superseded. Its
   licensing analysis remains correct: the project cannot be relicensed as
   proprietary while it links NewPipeExtractor and carries code adapted from
   BitChord/Metrolist.

## Consequences

- Anyone can read the source, file issues and fork the repository.
- GPL-3.0 obligations are unchanged and easier to satisfy, because the source
  is publicly reachable.
- The dashboard link in `README.md` and `PROGRESS.md` is valid again.
- Anyone who received an APK while the repository was private already has the
  right to the corresponding source; the public repository now covers that.
