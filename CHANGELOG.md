# Changelog

## 0.5.4 — new launcher icon

- **Stash got a proper launcher icon**: emerald-to-teal play ring on a deep green-black
  gradient, replacing the flat single-colour ring, with an Android 13+ monochrome
  layer for themed icons (and matching round variant).

## 0.5.3 — subtitle fixes and storage accuracy

- **Fix subs nudge now covers ±180 s** (0.5 s snapped slider), so a subtitle that is
  minutes out of sync can be corrected instead of only ±10 s; the red warning now
  only appears beyond the new limit.
- **Storage numbers now match Android Settings**: read via StorageStatsManager with
  the same default volume as system settings, falling back to StatFs only if the
  service is unavailable.
- **Titles are cleaned up**: trailing `(YYYY)`/`[YYYY]` years are removed from the
  display name (the year already has its own field), and download filenames that
  lost the leading “T” (e.g. “he Knight House”) are restored to “The Knight House”.

## 0.5.2 — automatic video-frame thumbnails

- **Automatic artwork without poster files**: when a title has no `poster.*` /
  `cover.*` / matching image in its folder, Stash now loads a frame from the
  video itself (system thumbnail first, `MediaMetadataRetriever` fallback).
  Works entirely offline — no INTERNET permission, no new storage permission.
- Poster images still win when present; the letter tile is now only the final
  fallback if even a frame cannot be extracted.
- Frames are decoded off the main thread and cached in the existing
  memory-bounded LRU cache.

## 0.5.1 — local poster artwork index

- **Local poster discovery** during the existing SAF folder walk: `poster.*`,
  `folder.*`, `cover.*`, `thumb.*`, `thumbnail.*`, or an image named after the
  video (`<video>.jpg` / `-poster.jpg`). Matches by film folder; no INTERNET
  permission and no new storage permission.
- **Posters now render** in Library cards and Detail (decoded/cached from the
  SAF URI with a memory-bounded loader); the tinted letter tile remains the
  fallback when artwork is missing or cannot be decoded.
- **No artwork filter is real**: matches only titles without an indexed poster
  instead of every title.
- Room schema v2 (`titles.posterUri`) with an in-place migration; existing scans
  survive and are filled by the next scan.

## 0.5.0 — M5: widget, Quick Settings tile, accessibility polish

- **Home-screen widget (4×1)** reading only the cached snapshot: Needs
  subtitles · Heavy · storage free % · temp, "Scan in Stash" when no data yet;
  tapping opens MainActivity on the Today tab (ACTION_OPEN_TODAY); refreshed
  from StashState/ScanService via local snapshot prefs — no INTERNET permission.
- **Quick Settings tile "Stash scan"** (TileService): active while ScanService
  runs; tap idle → starts existing foreground scan, tap while running → opens
  the app (no second scan); unlocks first if locked.
- **Accessibility**: poster cards announce title + subtitle verdict; Detail
  buttons announce "Play <title> in Vela", "Fix subs for <title>",
  "Compress <title>", "Share <title>"; remove maxLines clipping on action
  buttons; job progress line is a polite live region.
- README stages table corrected: M0–M4 shipped, M5 in progress.

## 0.4.2 — fix Undo/purge after Remove original

- `originalDoc` now looks up the renamed sibling by exact name in the same SAF
  folder (`<basename>.stash-removed`), so restore (Undo) and purge after snackbar
  timeout find the tree-backed document; previously the lookup searched for the
  original name and the dead pre-rename URI, so both were silent no-ops.
  Remove-original on an already-renamed file returns success instead of failing.
- Verified on 0.4.1: CBR 1.48 Mbps, AAC transcode (AC3→AAC 128k), resume after
  kill, output basename name.

## 0.4.1 — Compress bug fixes from device test

- Remove original now resolves the tree-backed SAF document (SingleDocumentFile
  cannot rename) so `*.stash-removed` rename + Undo works; sheet has its own
  SnackbarHost so Undo/queued messages are visible above the sheet.
- Heat abort no longer overwritten as Cancelled: sets FAILED with "Aborted:
  phone too hot"; starting a resumed job while already ≥75 °C pauses until cool
  instead of aborting at frame 0.
- HEVC encoder requests CBR when the codec supports it (stops ~1.68 vs 1.5
  Mbps overshoot); falls back to VBR otherwise.
- Non-AAC audio (AC3/EAC3/…) is decoded and encoded to AAC-LC 128 kbps in a temp audio-only MP4, then muxed into the output (heat-guarded); AAC sources still pass through.
- Sheet target text shows 1 decimal ("1.5 Mbps"); Start button debounced 800 ms
  (no instant "already running" flash); output name uses the source basename.

## 0.4.0 — M4 Compress: HEVC transcode sheet + queue

- Detail → Compress opens the Compress sheet: source size/bitrate, HEVC preset
  chips (1.5 / 2.0 / 2.5 Mbps, default 2.0), estimated output from duration, and
  the heat/screen-on note. Start enqueues a job; a second job is refused while
  one is active.
- CompressManager: decode-to-Surface → hardware HEVC (c2.qti.hevc.encoder) →
  MP4 with AAC passthrough when source audio is AAC; progress ring + ETA from
  measured fps; Cancel; heat guard pauses ≥70 °C, aborts ≥75 °C.
- Verify before replace: duration within 2 s, output smaller, track count
  checked; on success writes `<name>.compressed.mp4` next to the original via
  SAF and shows `X → Y GB`. Original kept until "Remove original" (rename with
  10 s Undo snackbar; purge on timeout).
- Room `compress.db` persists jobs; interrupted jobs are re-queued on launch,
  never silently dropped.

## 0.3.10 — spike output to external cache; accept --es or --eu uri

- SpikeActivity writes `spike-hevc.mp4` to `getExternalCacheDir()` so the file
  can be pulled and played for playability checks; accepts string or Uri extra.
  (0.3.9 device spike passed: c2.qti.hevc.encoder, 250 frames / 2445 KB in
  761 ms, 328.5 fps, 720x1280 2 Mbps.)

## 0.3.9 — M4 spike: hardware HEVC transcode probe

- Adds `SpikeActivity` (`am start -n com.demongroker.stash/.SpikeActivity --eu uri <content uri>`):
  decodes up to 10 s of a video into a Surface, encodes HEVC at 2 Mbps/30 fps
  via `MediaCodec`, muxes MP4, and reports source/encoder/frames/bytes/fps/temp
  on screen and under logcat tag `StashSpike`. Spike only — no UI yet.

## 0.3.8 — on-disk case preserved in displayed/copied path

- M3 accepted on device (0.3.7).
- `StashScanner` keeps the raw `RELATIVE_PATH` for `StashTitle.path` (display +
  copy) while still using the lowercased value for root/isClip matching, so the
  Detail path reads `Stash/Films/3 Idiots (2009)/…` and pastes validly into
  Termux/Linux.

## 0.3.7 — M3 complete: Stash Inbox share-target + copy path

- Stash Inbox: MainActivity receives ACTION_SEND `video/*` (stored as content
  URI + display name) and `text/plain` (links/text), persisted in prefs
  (`InboxStore`, max 50, deduped), with a third Inbox tab (entry list, tap to
  copy, remove, clear).
- Detail: path line added; long-press copies the title path with a
  "Path copied" snackbar.

## 0.3.6 — M3: Detail Share out, friendly device name on card

- Detail → Share now sends the video's SAF content URI via ACTION_SEND
  (video/*, ClipData grant, chooser with NEW_TASK); missing file or no handler
  shows a snackbar (stub replaced).
- Report card footer uses `ro.product.marketname` (e.g. POCO F8 Pro) via
  reflection with Build.MODEL fallback.

## 0.3.5 — M3 start: Play in Vela, report-card footer device name

- M2 closed on device (report card share verified, 0.3.4).
- Detail → Play in Vela now resolves the video's SAF document URI and sends an
  explicit ACTION_VIEW intent to `app.vela.player` with read permission; if Vela
  doesn't accept it, falls back to a chooser; a missing video or no handler
  shows a snackbar ("later stage" stub replaced).
- Report card footer now uses the real device model (`Stash · <Build.MODEL> ·
  N titles · M external subs`) instead of the hardcoded host name.

## 0.3.4 — fix report-card share crash

- `ReportCard.share` starts the chooser with `FLAG_ACTIVITY_NEW_TASK`
  (application context from the coroutine), attaches `ClipData` for the URI
  grant, and catches `ActivityNotFoundException` / `SecurityException`; the
  Today screen shows a snackbar if no share sheet is available instead of
  crashing.

## 0.3.3 — synced copies are first-class subtitle candidates

- `SubtitleLogic.normalizeStem` strips the trailing `synced` token, and
  `pickCandidate` (and the Fix-subs candidate list) ranks `*.synced.srt` ahead
  of `.en` variants, so a kept Apply-as-copy result is what the verdict cites.
- Fix-subs sheet warns when the current drift is larger than the ±10 s nudge
  ("Apply as copy alone won't clear the verdict").

## 0.3.2 — banner keeps last completed subtitle count during a scan

- `loadCached` no longer derives the banner count from cached titles (which
  briefly showed "2 files" mid-scan). `SafStore.subtitleCount` persists the
  last completed SAF walk's total and is updated only when a scan finishes, so
  the banner holds the previous settled value until the new walk completes.

## 0.3.1 — fix Apply as copy path relative to SAF tree root

- `SubtitleWriter.writeCopy` now resolves the video directory relative to the
  granted tree root (drops a leading segment matching `root.name`), fixing the
  off-by-one that made Apply as copy a silent no-op when the granted tree was
  `Stash` while `title.path` starts with `Stash/`. A null result now surfaces a
  snackbar "Couldn't write the copy — check the folder grant".

## 0.3.0 — M2: subtitle verdict detail, Fix subs sheet, multi-tree, report card

- Detail sheet shows the explicit subtitle verdict line (state + detail from
  `SubtitleLogic`, never asserting MISSING without a scan).
- Fix subs sheet: matching external `.srt`/`.vtt` candidates for the film,
  preview of the first three cues, ±10 s nudge slider (0.05 s step, snapped to
  0.5 s), "Apply as copy" writes `<video stem>.synced.srt` next to the video in
  the granted SAF tree (original untouched), undo snackbar deletes the copy and
  rescans. Selection + nudge are rememberSaveable and survive rotation.
- Multi-tree support: `SafStore` keeps a set of granted trees; Library button
  is now "Add folder"; the scanner aggregates subtitles from every tree.
- Report card PNG (1080×1350) via Today share icon: storage ring, subtitle
  health counts, top 5 heavy offenders; shared with the system share sheet
  through FileProvider (cache path only, no INTERNET permission).
- Cold-start nit: stats (storage / heat / battery) render a loading state
  instead of zeros until `readDeviceStats` lands.
- Play in Vela / Compress / Detail Share remain labelled "arrives in a later
  stage".

## 0.2.7 — count image-based subtitles (PGS / VobSub)

- `SubtitleProbe.classify` now counts PGS and VobSub tracks (`application/pgs`,
  `application/vobsub`, `dvd_subtitle`, any MIME containing pgs/vobsub/dvd_subtitle)
  as embedded subtitle tracks and flags them in `EmbeddedInfo.imageSubtitleTracks`.
  They count for "has subtitles"; drift checks never parse their cue text.
  Fixes Succubus (3 PGS) and Salon Kitty (6 PGS) reading "no subs"; Needs subtitles 11 → 9.

## 0.2.6 — embedded subtitle tracks via Media3 extractors

- SubtitleProbe now uses Media3 `MatroskaExtractor` / `Mp4Extractor` (media3 1.8.0) to
  enumerate tracks; the platform MediaExtractor hid MKV subtitle streams, so films
  like Memories of Murder (7 subrip tracks) read "no subs". Platform extractor kept
  as fallback; MIME classification extracted into pure `classify()` with unit tests.

## 0.2.5 — zero subtitle files in the granted tree is NOT_SCANNED, never MISSING

- `SubtitleLogic.verdict(...)` takes `subtitleFiles`; when the SAF scan ran but the
  granted tree yielded 0 subtitle files the verdict is NOT_SCANNED
  ("Granted folder contains no subtitle files — folder may be wrong") instead of
  a false MISSING on every film. StashScanner passes the real count.
- Library banner: "External subs scanned: 0 files — folder may be wrong";
  Today detail points to Change folder in Library.

## 0.2.4 — media roots moved to /storage/emulated/0/Stash

- VIDEO_ROOTS = `stash/films/`, `stash/clips/` (was movies/, download/0000, download/1dmp,
  download/videodroid). `isClip` = not under `stash/films/`. Adult/ is not scanned.
- SAF subtitle walk unchanged (depth 6): reaches `stash/films/<title>/*.srt` and `stash/subs/`.

## 0.2.3 — Library blank root cause

- Chip-row fade overlay used `fillMaxHeight()` inside the wrap-content chips Box, which
  stretched that Box to all remaining Column height and clipped the banner, scanning row
  and poster grid to zero height. Now `matchParentSize()` (does not affect parent size).
- Android 13+: asks for POST_NOTIFICATIONS on launch so the ScanService progress
  notification is visible.

## 0.2.2 — heat pill + Library scan-state fixes

- Heat pill: readHeat now only accepts thermal zones whose `type` names a temperature
  sensor and rejects non-temperature families (`lvl`, `ibat`, `socd`, `bcl`, `sdr`).
  Previously the max over all zones reported e.g. 114–120 °C from the battery
  current-limit level (`pmih010x-ibat-lvl0`). Falls back to the battery temperature.
- StashState Compose writes (`scanning`, stats, titles) now happen on the main thread;
  ScanService runs on a background dispatcher, and off-main writes could leave the
  Library on a stale/empty frame.
- Library scanning-empty state shows a centered "Scanning your library…" message
  instead of a blank area (banner and progress row stay above it).

## 0.2.1 — M1 device fixes

- Library root now applies the status-bar inset (no TopAppBar there, so the search
  field was sitting under the clock).
- Visible scanning state ("Scanning your library… n found") and the external-subs
  banner stays on screen while scanning; the empty state no longer fires mid-scan.
- The scan runs in a dataSync foreground service (`ScanService`) with an ongoing
  notification, so HyperOS can no longer freeze the process and kill a cold-start
  scan when the screen locks; `onResume` reloads the cached Room result.
- Chip-row edge fade widened to 32 dp with a stronger stop so clipped chips fade out.

## 0.2.0 — M1 real index

- Real MediaStore video index over Movies, Download/0000, Download/1DMP and
  Download/VideoDroid (READ_MEDIA_VIDEO, no MANAGE_EXTERNAL_STORAGE), persisted in Room.
- Embedded subtitle track probe with platform MediaExtractor (no extra grant), plus
  video codec read from the same pass; bitrate derived from size/duration.
- External subtitles via SAF folder grant (rooted at /storage/emulated/0): .srt/.ass/
  .vtt/.sub walked with DocumentFile, matched by normalised stem (language/release
  tokens stripped), cue table parsed and compared to duration.
- Subtitle state distinguishes NOT_SCANNED from MISSING: without the grant every
  film reads "subs: not scanned"; MISSING only after the scan ran. Today shows
  "needs subs (n) · m not scanned".
- Drift tolerance 2 s; candidates covering under half the runtime or unreadable
  cue tables are MISMATCH — never OK.
- Library: live titles, search/filters, long-press multi-select with selection bar,
  SAF grant banner ("Grant folder access" / "Change folder").
- Today reads live storage, battery, thermal and counts.
- Polish: amber missing-subs badge, neutral heat pill below 70 °C, 40 % poster cap,
  2x2 detail actions, single status-bar inset, chip-row fade, snackbar type.

## 0.1.0 — M0 shell

- New Android app: dark-first Compose shell with the Stash design system (ink/surface/mint
  palette, tabular figures, light theme variant).
- Navigation between Today, Library and Detail (sheet-free M0 version).
- Today: storage ring, heat + battery pill, three action cards (Needs subtitles, Heavy
  files, New since yesterday) wired to the matching library filter.
- Library: search, filter chips (All · Films · Clips · No subs · Heavy · No artwork),
  2-column phone / 4-column tablet poster grid with subtitle-health badges and empty state.
- Detail: poster hero, metadata chips, subtitle track list with verdicts, pinned action
  row (Play in Vela, Fix subs, Compress, Share) showing "arrives in a later stage".
- Fake data shaped like the real POCO scan: 9 bare films, 1 heavy outlier, 4 new clips.
- CI: one job on push builds tests + signed release APK; tag pushes also publish a release.
