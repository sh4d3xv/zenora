# ZENORA parity task list

Plan: `tasks/plan.md`. One checkbox per verifiable slice. Do not tick a box
without tests + build evidence.

## Phase B — offline / downloads

- [x] B1 storage + `downloads` table + migration 3→4
  - Evidence: `tools/validate_room_migrations.py` v1→v4 PASS; 176 host tests
    green; `DownloadDaoTest` (5) runs on CI x86_64 because Robolectric has no
    Linux/aarch64 native runtime; `assembleDebug` green (APK 2.6.0)
  - Verify: `sh gradlew testDebugUnitTest`, validator script, CI unit tests
- [x] B2 single-track download service
  - Evidence: `DownloadManager` (one-at-a-time queue, Room-backed), foreground
    `DownloadService`, `TrackDownloader` writes `<id>.<ext>.part` and only
    renames on a complete transfer; cancel/remove delete the part; 21 new JVM
    tests (naming, atomic store, downloader, queue) + DAO `resetRunning` test;
    download row in the shared track sheet shows live progress.
  - Unverified: progress notification and offline playback on a real device.
  - Verify: `sh gradlew testDebugUnitTest`, `assembleDebug`
- [ ] B3 offline playback preference
  - Acceptance: local file wins over stream; missing file falls back
  - Verify: selector unit test
- [ ] B4 Downloads screen + album/playlist batch
  - Acceptance: progress per item, storage total, delete all
  - Verify: compile + queue planner tests
- [ ] B5 auto-download worker + storage cap

## Phase C — Auralys extras

- [ ] C1 music alarm
- [ ] C2 extra widgets (turntable, playlist, recognition)
- [ ] C3 recognition (signature + capture + `/recognize`)
- [ ] C4 Discord Rich Presence (opt-in)
- [ ] C5 loudness normalization (default off)
- [ ] C6 daily sleep timer + speed presets
- [ ] C7 SponsorBlock
- [ ] C8 Listen Together (contract first)
- [ ] C9 Cast / DLNA
- [ ] C10 podcasts + video
- [ ] C11 statistics / Wrapped

## Checkpoints

- [ ] After B2: one track downloads and plays offline
- [ ] After B4: Downloads screen usable
- [ ] After C3: recognition returns a match or an honest failure
- [ ] After C6: playback settings match Auralys
