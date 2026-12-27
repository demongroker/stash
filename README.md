# Stash

Dark-first local media control room for Android. Shows what is in the phone's library,
what is wrong with it (missing or drifting subtitles, bloated bitrates, junk), and fixes
it in one tap. Offline: no backend, no accounts, no INTERNET permission.

- Package: `com.demongroker.stash` · minSdk 29 · target/compile 36 · arm64-v8a
- Stack: Kotlin 2.2.20, Jetpack Compose + Material 3, Navigation Compose, Room/DataStore/
  WorkManager/MediaStore/Media3 (added in later stages).
- Build toolchain mirrors the Vela build (AGP 8.13.0, Gradle 8.14.2).

## Stages

| Stage | Scope | State |
| --- | --- | --- |
| M0 | Shell: theme, nav, Today/Library/Detail with fake data, signed CI | shipped |
| M1 | MediaStore index, Room, poster fallback, search, filters, selection | shipped; local poster index 0.5.1 |
| M2 | Subtitle health probe, drift verdict, fix sheet, report card PNG | shipped 0.3.0 |
| M3 | Play in Vela, share in/out, Inbox, copy path | shipped 0.3.7 |
| M4 | MediaCodec HEVC spike, compress queue with heat guard | shipped 0.4.2 |
| M5 | Widget, Quick Settings tile, polish, accessibility pass | in progress 0.5.0 |

## Build

```sh
JAVA_HOME=$HOME/tools/jdk-17.0.20+8 ANDROID_HOME=$HOME/Android/Sdk \
  ./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Release signing comes from the `STASH_KEYSTORE`, `STASH_STORE_PASSWORD`,
`STASH_KEY_ALIAS`, `STASH_KEY_PASSWORD` environment variables (set as repository secrets
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` in CI).
