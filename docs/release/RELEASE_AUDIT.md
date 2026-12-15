# Zaman release audit

## Developer-signed GitHub APK · 7 December 2026

- The signed APK and its SHA-256 checksum are available on GitHub. The public APK was tested on an Android 15 emulator, including Start, Pause, Resume, and Finish. fdroidserver verified its signature against the independent local unsigned rebuild. [Public release](https://github.com/yi435/Zaman-offline-Android-study-timer/releases/tag/v1.0.0)
- The documented build command passed in a fresh anonymous clone of `v1.0.0`. All 122 unit tests passed, and the unsigned release APK matched the verified build byte for byte. [Build instructions](../BUILDING.md)
- Physical-device notification and backup checks are tracked in the [release checklist](RELEASE_CHECKLIST.md#physical-android-device-checks).

## Public source release · 6 December 2026

- The public tag `v1.0.0` points to `9e6398c0322e2413778a243f2192c9d7c89de9a2`. Zaman is `io.github.yi435.zaman`, version `1.0.0`, code `4`. The source release includes GitHub's source archives. [Public release](https://github.com/yi435/Zaman-offline-Android-study-timer/releases/tag/v1.0.0)
- A clean Gradle build passed 122 unit tests. Release lint reported 0 errors and 28 warnings. The manifest requests no internet permission. On Android 15, restoring and re-exporting a backup preserved both session records and the subject, including a 151-character topic and 1,464-character note.
- The enabled local copy of the F-Droid draft passed metadata lint, the build and both scans. Its unsigned APK matched the Gradle output byte for byte. SHA-256 `d4ca68a379ec1daa678587f4342ffca9c0f2e848c2693ab87ebeb14eb6503b91`.

## Launch repository preparation

The standalone launch repository, now `yi435/Zaman-offline-Android-study-timer`, uses cleaned history. The private build at `be296b5e460e50a631ef695daafb7bf480ef8747` linked to the launch repository under its earlier name. The clean Gradle build passed 121 unit tests, and APK inspection verified the source URL, application ID `io.github.yi435.zaman`, version `1.0.0` and code `4`. The upstream F-Droid draft with the new URLs parsed and passed local metadata lint. [Release checklist](RELEASE_CHECKLIST.md)

## 1.0.0 with final artwork

- Source `e51d95123dbc2e02c1b011feb6d4f3926dc143d1` builds `io.github.yi435.zaman` version `1.0.0` (code `4`). The APK contains the owner’s redrawn launcher art pixel for pixel. The original artwork and the 512 × 512 listing icon are in the repository. [Artwork source and terms](LICENSING_AUDIT.md#final-artwork)
- A clean Gradle build passed 121 unit tests. The release manifest has no internet permission. Unsigned APK SHA-256 `832ef9359b810de683871d20df8f208594e0aa1b9c8ded73da37073ca89f682b`.
- A test-signed release copy cold-launched on Android 15. Start, Pause, Resume and Finish worked and produced a session draft. A local enabled copy of the F-Droid recipe passed metadata lint and the source and APK scans. Its unsigned APK matched the Gradle output byte for byte.
- GitHub’s private repository still serves the retired PNGs by old object ID to authenticated requests. The current source and reachable history contain the owner’s redraw and the earlier project vector. Choose the public repository before setting up the source tag. [Release checklist](RELEASE_CHECKLIST.md)

## Earlier 1.0.0 preparation

- Verified source `01c95589970485ce36e8d39343f55f451d4fa619`, package `io.github.yi435.zaman`, version `1.0.0`, code `4`. The release manifest requests no internet permission and resolves the launcher foreground to the project’s earlier vector clock.
- A clean Gradle build passed all 121 unit tests across 16 suites and assembled the unsigned APK. SHA-256 `74887332e4cd01d274f748f9a31176ae2a8d48650984c1305d01e25771f0ca5e`. A test-signed copy installed and cold-launched on Android 15. The current F-Droid draft parsed and passed metadata lint in a local enabled copy. fdroidserver built the same pinned source, passed the source and APK scans, and produced a byte-identical unsigned APK.
- The tester release and tag were removed. The retired PNGs were removed from reachable Git history while preserving the development commits and their authorship. A fresh clone from GitHub contained neither retired PNG and the local object database no longer contains them. GitHub still returned the unreachable objects when requested by their IDs with authenticated access. [GitHub history cleanup](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
- This preparation preceded the owner’s final artwork. [Release and submission checklist](RELEASE_CHECKLIST.md)

## Earlier 0.1.0 rehearsal

- The original private revision contains the approved Apache-2.0 license and application ID `io.github.yi435.zaman`. The APK reports version `0.1.0` (code `3`), minimum API 26 and target API 35. The manifest uses the new ID for provider authorities and the app-specific signature permission. It requests no internet permission.
- Ran `./gradlew clean testDebugUnitTest :app:assembleDebug :app:assembleRelease --offline --no-daemon --no-build-cache --no-configuration-cache --console=plain`. All 121 unit tests passed across 16 suites. This run preceded the source commit and AGP embedded its parent revision.
- fdroidserver 2.4.6 linted an enabled copy of the recipe against the upstream categories. Its local source build and source and binary scans passed. The first Gradle APK differed only in the embedded Git revision. Once Gradle and F-Droid built the same commit, the unsigned APKs matched byte for byte (SHA-256 `982b89583572e9c9c9cc6b8993d684f0ceddc976d1b58846fcfa670a55a71231`). The F-Droid rehearsal used a private Git mirror and the host’s installed JDK 25.
- On Android 15, installed the private 0.1.0 RC and the new ID side by side. Saved a timed session in the old app, exported it with Android’s file picker and restored it in the new app. Stats showed the original four-second session.
- The exact F-Droid and Google Play listing checks for the new ID returned HTTP 404. The recipe has since been updated for 1.0.0.

[Current release checklist](RELEASE_CHECKLIST.md) · [F-Droid recipe](../../fdroid/metadata/io.github.yi435.zaman.yml)

## Earlier stable preparation · 5 December 2026

| Item | Verified on the private preparation commit |
| --- | --- |
| Source and version | the original private revision, `com.studytimer.app`, version `0.1.0`, code `3`. The application source and dependencies match the RC. The Android project diff consists of version fields and seven third-party notices. |
| Clean build | From a separate checkout, ran `./gradlew clean testDebugUnitTest :app:assembleRelease --offline --no-daemon --no-build-cache --no-configuration-cache` with JDK 25 and the previously populated dependency cache. All 121 tests across 16 suites passed, with zero skipped. Unsigned APK SHA-256 `fb760a2a5f0025b3a1957b56b191fecaee173f61d5841fd6e9ac506c1e980d35`. |
| F-Droid rehearsal | fdroidserver 2.4.6 linted an enabled copy, built the pinned stable source through its own Gradle wrapper, and passed its source and APK scans. The 15,040,494-byte result matched the Gradle APK exactly. The local host provided JDK 25 and a private Git mirror. |
| Android smoke test | Installed a temporary copy of the stable release variant signed with the existing debug certificate on a disposable Android 15 emulator. It cold-launched and executed Start, Pause, Resume and Finish. Finish returned the clock to zero and created one unsaved draft. |
| APK inspection | The built manifest reports the ID and version above and target API 35. Its permissions are exact alarms, boot completion, notifications and the app-specific signature permission. The archive contains both WAVs and all seven notices. |
| Listing and privacy | fdroidserver imported the stable English listing and three screenshots. The shots show a timer, full-screen clock and sample study statistics. Checked the privacy statement against manifest permissions, backup exclusions, the file picker, backup codec, timer repository and Android notification code. Erasing study data keeps the daily target. |
| Assets | Both alert sounds match the recovered project generator byte for byte. At this revision, the project license and logo rights were still pending. [Licensing audit](LICENSING_AUDIT.md) |
| History | Gitleaks 8.30.1 scanned all local refs with full history and redaction. It found no recognized secrets. A complementary pattern and filename check also covered removed blobs. Commit metadata contains one personal email identity, and older documents contain local machine paths. At that time, the private prerelease still carried its APK. Review those exposures before changing repository visibility. |

This was the original private draft pin. Refer to the current preparation above for the new ID and draft. [Owner decisions and release steps](RELEASE_CHECKLIST.md) · [Build recipe and signing](FDROID_COMPATIBILITY.md)

## Historical RC evidence · 5 December 2026

The following measurements record the retired private release candidate and the notice-only rehearsal that followed it. Its release and tag have been removed.

## Source, identity and versions

| Item | Verified value |
| --- | --- |
| Repository | `https://github.com/yi435/Zaman`, private, default branch `main` |
| Source | `v0.1.0-rc.1` (retired) |
| History at audit | 17 reachable commits, one annotated tag, one GitHub prerelease with a debug-signed tester APK |
| Package ID and namespace | `com.studytimer.app` in Gradle and the built APK |
| App version | `0.1.0-rc.1`, code `2` in Gradle and the APK |
| Supported Android | Minimum API 26 (Android 8), target and compile API 35 (Android 15) |
| Build | Gradle 9.4.1, AGP 9.1.1 with built-in Kotlin, Compose compiler plugin 2.2.10, KSP 2.3.6, Java target 17, Gradle daemon JDK 25 |
| Release configuration | No release signing configuration, shrinking off, standard AGP release variant. The only checked-in JAR is the Gradle wrapper. |

The F-Droid package API, the current fdroiddata metadata path and the public Google Play listing for the exact package ID returned HTTP 404. The official active and archive index-v2 catalogs also had no entry (5,094 and 5,535 package IDs checked, respectively). This checks those registries at audit time. Private, removed and unpublished apps can still use the same ID. Control of the reverse-domain name `studytimer.com` has not been established. The project later chose the GitHub-based ID shown above. Android treats a later rename as a different app. [F-Droid lookup](https://f-droid.org/api/v1/packages/com.studytimer.app) · [fdroiddata lookup](https://gitlab.com/fdroid/fdroiddata/-/blob/master/metadata/com.studytimer.app.yml) · [Play lookup](https://play.google.com/store/apps/details?id=com.studytimer.app)

## Fresh build evidence

Two separate clean clones used the tag above, Android SDK Platform 35, Build Tools 36.0.0 and OpenJDK 25 (Android Studio JBR 25.0.4.1 on the host). Neither clone had a copied SDK path or a project-specific secret. Only debug tasks used the workstation's existing development certificate.

```sh
./gradlew clean testDebugUnitTest assembleDebug assembleRelease \
  --no-build-cache --no-configuration-cache --no-daemon --console=plain
```

| Run | Inputs | Result |
| --- | --- | --- |
| A | Empty Gradle user home, online dependency resolution | Clean debug and unsigned release assembled. 121 tests across 16 JUnit suites passed, zero failures/errors/skips. |
| B | Different checkout path, populated Gradle dependency cache, same command with `--offline` | Same build and test results. |
| C | Local fdroidserver 2.4.6, F-Droid's wrapper, local mirror of tag, release build, source and APK scan | One build succeeded. Scanner reported zero problems. |
| D | Fresh official F-Droid Trixie CI container, Debian OpenJDK 25.0.5.1, clean source, SDK 35 and Build Tools 36.0.0, F-Droid wrapper | Release assembled in 3m 57s. |

All four unsigned APKs were **15,025,720 bytes** with SHA-256 `d11b14add8fd41605020c31c58755d155a77b673c844d5022b1523f5489d0f39`. Runs A and B also had identical contents across all 162 ZIP entries. These hashes identify the audited unsigned artifact. The older downloadable debug APK is a different artifact.

AGP's release-critical lint tasks ran during assembly. The cold build printed a host Android SDK XML-version warning and completed. The app's tests exercise the timer engine, session validation, statistics, goals, backup parsing and rollback, alert and PiP decisions, among other domain logic. There are no app-owned instrumentation tests under `app/src/androidTest`. [Build and install instructions](../BUILDING.md)

## RC rehearsal with third-party notices

The notice rehearsal added seven third-party files to the RC binary. A fresh checkout plus the prepared notice files passed `clean testDebugUnitTest assembleRelease --offline` with all 121 tests passing. The unsigned result has SHA-256 `60420ac7c31c2c485861c3f0438191b9e81ce9e319ea8d95b98fb4bb662da238`. Compared with the RC, it adds seven files under `assets/licenses/`. All 162 existing ZIP entries have identical contents, including the executable code, manifest and resources. Each added file matches its source byte-for-byte. The Trixie container rebuilt the prepared source with the same hash. Its launcher was JDK 21 with the Debian JDK 25 installed for the daemon. The prepared APK also passed the F-Droid binary scan. This hash belongs to the uncommitted preparation build. The stable version and its measured hash appear above.

## Android smoke test

A disposable Pixel 7 emulator ran Android 15/API 35, x86_64. `apksigner verify` confirmed that Gradle's release output lacked a signature. A temporary copy of that **release variant** was signed with the existing debug certificate for installation and passed signature verification. ADB installed it successfully.

- The app cold-launched on Focus. Start advanced the stopwatch, Pause showed the paused value and Resume continued it.
- Finish returned the timer to zero and created one unsaved draft. Stats showed zero saved sessions at that point.
- Settings opened, and a force-stop followed by a cold launch preserved the draft. Opening and saving it put one four-second session in Stats. The total, average and unassigned subject row each showed four seconds.
- This run covers startup, timer control, draft persistence and saving. Physical-device alarm delivery, vendor battery policies, every supported Android version and a production-certificate upgrade still need device testing.

## Permissions, network and data

Inspection covered the Kotlin source, release dependency graph, resources and the final manifest extracted with `aapt2`.

| Permission in the release APK | Purpose checked in code |
| --- | --- |
| `SCHEDULE_EXACT_ALARM` | Schedule the end of a timed phase. If access is unavailable or revoked, the scheduler uses an inexact alarm. |
| `RECEIVE_BOOT_COMPLETED` | Reconcile persisted timer state after reboot. |
| `POST_NOTIFICATIONS` | Ongoing timer controls and completion alerts, with an optional Android 13+ prompt in Settings. |
| `com.studytimer.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX-generated, app-signature-level protection for dynamic receivers. |

The release manifest has no internet, advertising ID, broad file access, foreground-service or overlay permission. An app-source search found the GitHub Settings link, which opens an external browser. The resolved graph and F-Droid binary scan found no advertising, proprietary tracking or analytics SDK. Gradle downloads are build-time traffic.

The timer-action and alarm receivers are private. The boot and exact-alarm change receivers check the broadcast action. The launcher activity is exported. AndroidX's exported profile installer receiver requires `android.permission.DUMP`. The sound FileProvider grants access to individual private sound files. Room's service and AndroidX's initialization provider are private. Backup XML excludes app data from automatic cloud and device-transfer backup. Manual JSON exports are readable by whoever can access the chosen destination. [Privacy details](../../PRIVACY.md)

## Dependencies, assets and source history

The resolved `releaseRuntimeClasspath` contained 143 external module coordinates, including BOMs and multiplatform metadata. Direct POMs declared Apache-2.0 for 141. Guava's `listenablefuture:1.0` inherits Apache-2.0 from `guava-parent:26.0-android`. AndroidX's repackaged protobuf declared BSD-3-Clause. AndroidX Graphics Path and DataStore contribute native libraries for four ABIs. No app CMake/NDK task or bundled SDK is in the source tree. License texts, asset provenance and outstanding distribution obligations are recorded separately. [Resolved runtime inventory](../release-runtime-licenses.tsv) · [Licensing audit](LICENSING_AUDIT.md)

A pattern and filename review of **294 unique reachable Git blobs** (8,560,950 bytes), including removed files, found no matches for common private-key blocks, key stores, cloud/GitHub/Slack/API tokens, or quoted credential assignments. Arbitrary secret formats, ignored files and outside services fall outside that scan. Earlier documentation includes local paths and author information that will become visible with the Git history. No history rewrite was performed.

The wrapper JAR's SHA-256 matches Gradle's published 9.4.1 value, `55243ef57851f12b070ad14f7f5bb8302daceeebc5bce5ece5fa6edb23e1145c`. The upstream wrapper properties validate the distribution URL but do not pin the ZIP's SHA-256. F-Droid's wrapper checks it independently. Pinning the published distribution checksum in a future release commit and maintaining Gradle dependency verification metadata would strengthen future rebuilds. [Gradle wrapper checksum](https://services.gradle.org/distributions/gradle-9.4.1-wrapper.jar.sha256) · [Distribution checksum](https://services.gradle.org/distributions/gradle-9.4.1-bin.zip.sha256)

[Release checklist](RELEASE_CHECKLIST.md) · [F-Droid compatibility and signing](FDROID_COMPATIBILITY.md)
