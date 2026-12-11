# ADR-001: Private repository, GPL-3.0 retained

## Status
Superseded by ADR-002 for the repository visibility decision.
The licensing analysis below still applies unchanged.

## Date
2026-12-08

## Context

The owner asked for the shipped APK to be "closed source". The project cannot
be relicensed as proprietary in its current form:

- `app/build.gradle.kts` links `com.github.TeamNewPipe:NewPipeExtractor:v0.27.1`,
  which is GPL-3.0. Distributing an APK that links it creates a combined work
  that must be conveyed under GPL-3.0.
- `NOTICE.md` records files adapted from BitChord and Metrolist, both GPL-3.0.
  Those files remain GPL-3.0 regardless of the repository's visibility.
- Making the source private does not change either obligation. Hiding source is
  not the same as closing it: GPL-3.0 requires that recipients of a binary can
  obtain the corresponding source.

At the same time, nothing requires the source to be hosted publicly. Private
development is compatible with GPL-3.0 as long as the source is delivered to
people who receive the binary.

## Decision

1. The GitHub repository `sh4d3xv/zenora` is **private**.
2. The project stays under **GPL-3.0**. `LICENSE`, source headers and
   `NOTICE.md` are unchanged.
3. Anyone who receives a ZENORA build can request the corresponding source from
   the distributor, as GPL-3.0 §6 requires. The distributor must keep a copy
   available for at least three years.
4. No proprietary EULA is added, because it would contradict the licenses of
   the linked and adapted components.
5. GitHub Pages is disabled as a side effect (Pages for private repositories is
   not available on the current plan). The dashboard in `docs/` stays in the
   repository and can be published separately if wanted.

## Alternatives considered

### Relicense the whole project as proprietary
Rejected: not possible without permission from every GPL copyright holder
(Metrolist, BitChord, NewPipe). Rewriting every adapted file and replacing
NewPipeExtractor would be required first.

### Remove NewPipeExtractor and keep the rest proprietary
Not rejected forever, but out of scope now. Reaching a genuinely proprietary
build requires:

- a ZENORA-owned stream resolver with no GPL code (InnerTube plus signature
  handling written in-house), proven by a clean-room audit;
- removal or rewrite of every file listed in `NOTICE.md`;
- the same audit for anything ported from the Auralys APK, which is itself a
  Metrolist fork.

Until that audit exists, claiming a proprietary license would be inaccurate.

### Keep the repository public
Rejected by the owner's choice.

## Consequences

- The public dashboard URL `https://sh4d3xv.github.io/zenora/` now returns 404.
  Documentation was updated to point at the local `docs/` copy.
- Existing public forks (if any) are detached by GitHub and keep their own
  copies; that is expected and cannot be undone.
- Distribution now has an obligation: keep the source tree available and hand
  it over on request. This applies to friends, testers and any future store
  listing.
- CI workflows in the private repository still run for the owner; outside
  contributors need an invitation.

## Follow-up

- Add a source-availability line to the About section of the app.
- If the owner later wants a true proprietary build, start with a resolver
  replacement plan and a NOTICE audit before changing any license file.
