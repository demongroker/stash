# Changelog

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
