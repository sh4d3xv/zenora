# Implementation Plan — ZENORA ↔ Auralys/Metrolist parity

Goal: make ZENORA behave like the shipped Auralys build (a Metrolist fork) and
like Spotify for the parts users actually feel: accounts, downloads, offline,
alarm, widgets, recognition, presence, and a player that never lies.

Rules that do not change:

- One Media3 `MediaLibraryService`; no second player for UI.
- No secret in the APK. Owner secrets live in Supabase; users only tap Connect.
- GPL-3.0, package `com.zenora.music`, Room migrations are additive and
  validated by `tools/validate_room_migrations.py`.
- Every slice ends with `testDebugUnitTest` green and `assembleDebug` passing.
- Runtime-only claims (visuals, audio) are marked unverified until a device run.

## Architecture decisions

1. **Offline is a cache, not a second library.** A downloaded track keeps its
   existing `TrackEntity` row and gains a local file path + quality + byte size.
   Playback asks "is there a usable local file?" before resolving a stream.
2. **Downloads are a foreground service with a WorkManager backstop.** The
   service owns the queue while the app is alive; WorkManager finishes or
   retries after process death. Files live in `filesDir/media/<trackId>.<ext>`
   so uninstall removes them without touching the user's own music.
3. **Recognition is split.** Signature generation is pure Kotlin and unit
   tested; the network call goes through the optional backend `/recognize`
   proxy so the Shazam endpoint and rate limits are not in the APK.
4. **Presence (Discord RPC) is opt-in and degrades to "not configured".** The
   application id is a public build value; no token is shipped.
5. **Widgets are RemoteViews only.** No Compose in receivers. Each widget has a
   pure snapshot type so rendering logic is testable.
6. **Alarm uses AlarmManager + a receiver that starts playback** through the
   existing MediaSession, not a separate player.

## Task list

### Phase A — already shipped

- [x] 2.4.0: backend Last.fm proxy, backend translation, gapless-aware crossfade,
      bounded auto-skip.
- [x] 2.5.0: YouTube Music sign-in (encrypted cookie + SAPISIDHASH), Spotify
      PKCE with client id from `/config`, sign-in UI.

### Phase B — Spotify-defining core (offline)

- [ ] **B1. Download storage + DB** — `downloads` table (trackId, state, path,
      bytes, quality, updatedAt), DAO, migration 3→4, schema export.
      Acceptance: migration validator passes; DAO covered by an in-memory test.
- [ ] **B2. Single-track download** — resolver writes an atomically-renamed file;
      row state `QUEUED → RUNNING → DONE|FAILED`; cancel and delete.
      Acceptance: unit test for naming/state machine; UI shows progress.
- [ ] **B3. Offline playback** — playback prefers a `DONE` local file, falls back
      to streaming; deleting a file never breaks the queue.
      Acceptance: resolver-selection unit test.
- [ ] **B4. Downloads screen + batch** — download album/playlist, per-item
      progress, storage total, "delete all", Wi-Fi-only toggle.
      Acceptance: screen compiles, batch dedupes, tests for the queue planner.
- [ ] **B5. Auto-download** — optional "download liked songs" and "refresh
      downloads" worker with a storage cap.

### Phase C — Auralys extras

- [ ] **C1. Music alarm** — time picker, repeat days, AlarmManager, receiver that
      starts the queue, dismiss/snooze notification.
- [ ] **C2. Widgets** — turntable/playlist/recognition widgets beside the current
      one, all RemoteViews with pinned snapshots.
- [ ] **C3. Recognition** — `ShazamSignatureGenerator` port + `AudioRecord`
      capture + `/recognize` backend proxy + result sheet that plays/saves the
      match.
- [ ] **C4. Discord Rich Presence** — opt-in, public app id, idle/paused states,
      never blocks playback.
- [ ] **C5. Loudness normalization** — ReplayGain-style audio processor with a
      per-track gain column and a Settings toggle; default off until measured.
- [ ] **C6. Daily sleep timer + speed presets** — "stop at 23:30 daily" and
      saved speed/pitch presets.
- [ ] **C7. SponsorBlock** — category settings + segment skip in the service.
- [ ] **C8. Listen Together / Device Connect** — contract-first: define the
      message schema, then a WSS relay in the backend, then two-device test.
- [ ] **C9. Cast (DLNA first)** — SSDP discovery + AVTransport control; Google
      Cast only if a dependency and a real device exist.
- [ ] **C10. Podcasts / video** — feed model, episode progress, video surface in
      the player.
- [ ] **C11. Statistics / Wrapped** — yearly summary from history, shareable
      image.

## Checkpoints

- After B2: installable APK where one track downloads and plays offline.
- After B4: Downloads screen usable end to end.
- After C3: recognition returns a real match or an explicit failure.
- After C6: settings parity with Auralys' playback section.

## Risks

| Risk | Impact | Mitigation |
| --- | --- | --- |
| YouTube resolver URLs expire mid-download | High | download via ranged requests, retry with a fresh resolve, cap retries |
| Storage blow-up on large playlists | High | byte budget, Wi-Fi-only default for batches, visible total |
| Room migration mistakes | High | additive columns, exported schema, validator in CI |
| Recognition endpoint unofficial | Med | backend proxy + explicit failure state |
| No device available | High | pure-logic tests, feature flags, honest release notes |

## Open questions

- Which storage cap should be the default (2 GB? 5 GB?)
- Should downloads be visible in the system Files app (MediaStore) or private?
  Plan assumes private, deletable from Downloads.
