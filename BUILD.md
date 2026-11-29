# GetGo v1 — Build & Verification Report

## Result: BUILD SUCCEEDED (byte-verified, NOT run on a phone)

- APK: `build/manual/GetGo-v1.0.0-debug.apk`
- Size: 38,028 bytes
- SHA-256: `5399daead4a70be2ac74ec5da479b88ec2523adae52ad0f1ddf169a0addd3526`
- File type: `Android package (APK), with AndroidManifest.xml, with APK Signing Block`
- Package: `com.taki.getgo`, versionCode `1`, versionName `1.0.0`
- Label: `GetGo`, launchable activity: `com.taki.getgo.MainActivity`
- minSdk `26`, targetSdk `34`, compileSdk `34`
- Permissions (badging, exactly two, no others):
  `android.permission.INTERNET`, `android.permission.ACCESS_NETWORK_STATE`
- Signature: apksigner verify — v2 scheme true, v3 scheme true,
  1 signer. v1 scheme false is expected, not a failure: v1 (JAR)
  signing is for pre-Android-7 devices and minSdk here is 26,
  so v2+v3 cover every device this app can install on. An
  explicit `--v1-signing-enabled true` flag was tried and did
  not change this; it was not chased further because it cannot
  affect installability on minSdk 26+.
- Contents (16 entries): AndroidManifest.xml, classes.dex,
  resources.arsc, 2 layouts, 8 drawables, META-INF signature files.
- Dex classes verified with dexdump: MainActivity,
  SettingsActivity, Prefs, DownloadIndex (+Entry), AnimHelper,
  and R classes — all present, no missing class.
- Build script: `build/build-manual.sh` (aapt2 compile/link,
  javac, d8, zipalign, apksigner). Full log: `build/build.log`.
  Warnings only: javac source-8 obsolescence warnings and a
  deprecation note; no errors.
- Gradle was NOT run locally (known VM daemon loopback failure;
  not retried in a loop, per the task constraint). The Gradle
  project structure and `.github/workflows/build-apk.yml`
  (assembleDebug) are included for Actions, but that workflow
  has NOT run, because the repo is not published yet.

## Build fixes made along the way (not hidden)

1. `android:style` → `style` on the ProgressBar (aapt2 link error).
2. d8 needs explicit `.class` files, not a directory input.
3. Script `cd` left zipalign in the wrong directory — fixed
   with a subshell for the `aapt add` step.
4. First badging showed empty version and implied legacy
   storage/phone permissions — fixed with `<uses-sdk>` in the
   manifest and `--version-code 1 --version-name 1.0.0` on link.
   Badging is now clean (see above).

## What works in code (structure-verified, runtime untested)

- Design 1: paste field on top, large central Download button,
  recent chips below, bottom nav Downloads / Settings only.
- Paste from clipboard, Video / Audio Only choice, quality
  spinner (video: Best/1080p/720p/480p/360p; audio: Best/128/96).
- Direct-file download with progress, Cancel, filename from
  Content-Disposition or URL, saved via MediaStore to
  `Download/GetGo` (API 29+) or app external Downloads on older
  versions, plus a local index file for Recent/Library.
- Dark mode toggle, Liquid Glass toggle (default OFF,
  Android frosted-glass lookalike, NOT Apple Liquid Glass),
  small engraved "Taki" credit in Settings → About,
  GitHub line `GitHub: takidz507 — github.com/takidz507/getgo`.
- Legal note in-app (Settings + home footer).

## What does NOT work in v1 (honest limits)

- YouTube / TikTok / Instagram / X / Facebook site extraction:
  NOT implemented, NOT bundled, refused with a clear message.
  Do not present this APK as downloading from those sites.
- Audio extraction (FFmpeg): NOT implemented; a video file
  picked in Audio Only mode is saved whole, with that note shown.
- Torrent/magnet, course-login downloading, in-app player,
  flashcards, MCP: NOT implemented, deliberately out of scope.
- Quality for direct files: the file is saved as-is; quality
  is recorded/shown but cannot change a single direct file.
- Resume: NOT implemented; Cancel stops and discards progress.
- Runtime behaviour (tap flow, real download, dark/glass
  appearance on a phone) has NOT been tested on a device.
  On-device testing by Taqi is still required before any
  claim that "it works on a phone".

## Animations — implemented

In `app/src/main/java/com/taki/getgo/AnimHelper.java`,
all light, all respecting Android's animator-duration-scale = 0
(system animations off = instant changes, no new setting):

- Button press: 110 ms shrink to 0.96, 140 ms return.
- Download pulse: scale 1.0 → 1.04, 1000 ms cycle, cancelled
  on end / failure / cancel.
- Animated progress steps (API 24+), progress bar + Cancel
  fade in on start, fade out on finish.
- Fade in/out screen transition Home ↔ Settings.
- Lists fade in on refresh; status fades in on completion;
  About card fades on Liquid Glass toggle change.
- Completion bounce: hero button 1.0 → 1.12 → 1.0
  (180 + 220 ms). No sound, no dialog, no confetti.

## Animations — left out (honest)

- Lottie / JSON animations (dependency + size).
- Button morphing into a progress ring (custom drawing,
  too much for a simple v1).
- Shared-element transitions (fade already gives smoothness).
- Haptics on completion (visual feedback only in v1).

## Unfinished / not changed

- GitHub repo `takidz507/getgo` does NOT exist yet — NOT
  published, per the task instruction. The repo link in the app
  and README is the planned link only and will 404 until published.
- GitHub Actions workflow NOT run (needs the published repo).
- `~/workspace/downloader-app/SPEC.md` and
  `~/workspace/downloader-designs/` were NOT overwritten.
- No new permissions were added beyond INTERNET +
  ACCESS_NETWORK_STATE. No torrent, course-login, or extra
  tools were added.
- Creative proposals NOT implemented (need Taqi's explicit
  say-so): yt-dlp site extractor, FFmpeg audio extraction,
  share-sheet receiving, resume, in-app player, Arabic UI
  localisation. See README for the full list.

---

# GetGo v2 — Build & Verification Report (NOT yet built in Actions)

## Result: CODE COMPLETE, BUILD NOT PROVEN — do not present v2 as working yet

- Version: versionCode `2`, versionName `2.0.0` (app/build.gradle).
- Package, Design 1, Settings, animations, legal note: UNCHANGED
  from v1 (verified by reading the v1 files before editing;
  no layout, style, Prefs, DownloadIndex or AnimHelper file
  was modified in v2).
- New dependency (pinned, never floating):
  `io.github.junkfood02.youtubedl-android:library:0.18.1`
  and `:ffmpeg:0.18.1`. aria2c deliberately NOT included.
- New code (all in MainActivity.java, single-file change on
  purpose, to avoid cross-file mismatches):
  - Generic routing: direct file extensions → v1 direct path;
    everything else → yt-dlp extractor. No site allowlist.
  - Engine init once: `YoutubeDL.init` + `FFmpeg.init`,
    with a distinct "engine failed to start" status.
  - Title preview via `YoutubeDL.getInfo` + reflection on
    `getTitle()` only — best-effort, never a gate. If the
    preview fails, the execute step is still attempted and
    its result is what is reported.
  - Real format selectors (see README): capped choices have
    no final "/best" fallback. Audio: bestaudio + FFmpeg
    `--extract-audio` to MP3 at 128K / 96K / best VBR (0).
  - `--no-playlist`, `--no-mtime`, `--restrict-filenames`
    on every extractor request.
  - Progress via the sample app's `Function3<Float, Long,
    String, Unit>` callback, called as
    `execute(request, "getgo-download", callback)`.
  - Cancel via `destroyProcessById("getgo-download")` in
    addition to the v1 thread interrupt.
  - Output: yt-dlp writes to `getExternalFilesDir/getgo-yt`
    (a plain path it can write), then the app moves the
    finished file into Download/GetGo via MediaStore and
    indexes it exactly like v1. Stale temp files are cleared
    before each extractor run so the newest-file scan cannot
    pick up an old download.
- Manifest: `extractNativeLibs="true"` and
  `requestLegacyExternalStorage="true"` added, as the
  upstream library README requires. No new permission.
- Strings: version label → v2.0.0, audio note updated for
  the direct-vs-site distinction, new engine/found/no-file/
  site-failed strings added. No string, ID, drawable or
  style referenced in Java is missing (checked by script,
  see below).

## Workflow fix (v1 run 41700130593)

- v1 failure: `android-actions/setup-android@v3` failed with
  sdkmanager "Failed to find package 'tools'" (exit 1) BEFORE
  Gradle, so Build debug APK and Upload APK were skipped.
- v2 fix in `.github/workflows/build-apk.yml`:
  - Removed the setup-android step entirely. ubuntu-latest
    already ships an Android SDK (ANDROID_HOME /
    ANDROID_SDK_ROOT pre-set), so the step was redundant
    and was the failing step.
  - Replaced `./gradlew` with the official
    `gradle/actions/setup-gradle@v3` + plain `gradle
    assembleDebug --stacktrace`. Reason, not hidden: the
    repo has NO gradlew wrapper script (only
    gradle-wrapper.properties), so `./gradlew` would have
    failed next even after the setup-android fix. One
    attempt was made to generate the wrapper with the local
    Gradle 8.11.1 + JDK 21; it failed with the known VM
    daemon loopback error ("Could not receive a message
    from the daemon") and was NOT retried in a loop, per
    the task constraint — the workflow was changed instead.
  - Workflow name ("Build GetGo debug APK"), job name
    ("build") and artifact name ("GetGo-debug", path
    `app/build/outputs/apk/debug/app-debug.apk`) are
    UNCHANGED from v1, as required.

## Local verification actually done (and its limits)

- All XML files parse (Python ElementTree over every XML
  in the project, excluding build/).
- Workflow YAML parses; job, steps and artifact verified.
- Cross-file script: every R.string / R.id / R.drawable /
  R.style referenced in Java exists in resources — zero
  missing. Java brace/paren counts balance in every file
  (MainActivity: 157/157 braces, 577/577 parens).
- Upstream API used is only what the upstream README and
  sample app confirm: init, FFmpeg.init, getInfo/getTitle,
  YoutubeDLRequest + addOption, execute(request, processId,
  Function3 callback), destroyProcessById. The one
  deliberately unpinned surface is VideoInfo's package
  (inferred from the library's main package); it is used
  ONLY via reflection for the title, so a change there
  degrades to "no title preview", not a build failure.
- Gradle was NOT run locally (known VM daemon failure, see
  above). The manual aapt2/d8 pipeline was NOT used for v2:
  it cannot resolve external AAR/Python dependencies, and
  pretending otherwise would be a fake build.
- **Therefore: v2 is NOT byte-verified and NOT run on a
  phone. The Actions build (after the parent pushes) is the
  required proof for: dependency resolution, compilation,
  APK size, signature, and that the extractor actually
  starts on a device. Until that run succeeds, do NOT claim
  "YouTube works" — claim only "v2 code is complete and
  ready for an Actions build".**

## What still does NOT work in v2 (honest limits)

- yt-dlp auto-update: NOT implemented. A site that breaks
  after yt-dlp changes will need a library/app update.
- Login-only / DRM / paywalled content: NOT supported,
  by design (see README legal limits).
- Playlists: only the single linked video is downloaded
  (--no-playlist), never the whole playlist.
- Resume: NOT implemented. Cancel discards progress.
- Share-sheet receiving, in-app player, Arabic UI,
  ABI splits: NOT implemented (see README proposals list).
- On-device runtime (engine first-run extraction time,
  a real YouTube/TikTok/Instagram download, dark/glass
  appearance): NOT tested in v2.

## Unfinished / not changed (explicit)

- NOT pushed to GitHub, per the task instruction. The
  parent must push (git, as with v1) and then check the
  Actions run before delivering any v2 APK.
- The v1 manual APK in `build/manual/` was NOT rebuilt
  and must NOT be presented as v2 — it is direct-links-only.
- `~/workspace/downloader-app/SPEC.md` and
  `~/workspace/downloader-designs/` were NOT overwritten.
- No PDF/EPUB reader, music player, 158 tools, flashcards,
  MCP, torrent, or course-login feature was added, per
  Taqi's confirmed scope ("download capability only").
- No proprietary or unclear-licence component was added.

## Phase 8 — unit tests (2026-11-06)
- `gradle testDebugUnitTest` (same env as assembleDebug). 39 tests:
  ProgressTextParser (8), FormatPicker (6), FormatCodec (4),
  LinkParser (5), FormatUtils (5), DashboardUiState (10),
  DashboardSmokeTest (1, Robolectric Compose render check).
- Egress CA ROTATES: the Hatch CA imported into the JDK cacerts in
  Phase 1 went stale (old fingerprint FD:86:93:84…, current
  A5:F8:8A:C2…). If a fresh dl.google.com / Maven fetch fails with a
  PKIX "signature check failed", re-import the CURRENT CA:
  `keytool -delete -alias hatch-egress-ca` then `-import` from
  `/run/hatch/egress-tls/hatch-egress-ca.pem` into BOTH
  ~/workspace/tools/jdk21 and ~/jdk17 cacerts (storepass changeit).
- Robolectric quirks in this sandbox:
  * The test JVM runs as root, so its user.home is /root — NOT ~.
    Robolectric's default local repo (~/.m2/repository) is therefore
    the wrong place. The android-all jar is pre-seeded in
    `.robolectric-deps/` (git-ignored, 150 MB) and
    `robolectric.dependency.dir` is set to it in app/build.gradle
    ONLY when that dir exists. In CI the dir is absent, so
    Robolectric downloads android-all from Maven Central itself
    (direct internet on the runner) — forcing the property to a
    missing dir makes every Robolectric test fail at setup
    (LocalDependencyResolver, IllegalArgumentException).
  * SDK 35 has no android-all jar here ("API level 35 is not
    available") — the smoke test uses `@Config(sdk = [34])`.
  * Robolectric's own fetcher cannot reach Maven Central here
    (no proxy configured for its HTTP client), so any NEW
    android-all version must be pre-seeded the same way:
    download the jar from repo1.maven.org into
    `.robolectric-deps/` FLAT (just the jar file, no Maven
    subdirectories — LocalDependencyResolver looks for the bare
    filename: `android-all-instrumented-14-robolectric-10818077-i6.jar`).
  * The smoke test renders the real dashboard (paste field +
    Download button) under SDK 34 with native graphics.

## Beta release checklist

1. Bump `versionCode` in app/build.gradle (all 6.1 betas share
   versionName "6.1" — versionCode is what the update check
   compares). Push to main; CI runs `testDebugUnitTest` first,
   then builds the 5 APKs.
2. Download the `GetGo-debug` artifact, byte-verify with aapt +
   apksigner (package, versionCode, signature, launchable
   activity), compute SHA-256. Compare the signing fingerprint
   with the previous beta's — it must be IDENTICAL (see 5).
3. Create the GitHub release (tag `v3.0.0-betaN`) with the 5 APKs
   named `getgo-v3.0.0-betaN-<abi>.apk` and honest notes.
4. Update `beta.json` in the PUBLIC repo takidz507/getgo (main):
   `{"tag": "v3.0.0-betaN", "versionCode": N, "url":
   "https://github.com/takidz507/getgo-beta/releases/tag/v3.0.0-betaN"}`.
   The beta's update checker reads this file from
   raw.githubusercontent.com — if it is stale, the in-app check
   reports the wrong version. Verify the fetch with curl.
5. SIGNING (fixed in beta6.1): the CI workflow builds debug APKs
   signed with the committed `beta-debug.keystore` (alias
   getgo-beta, SHA-256 fingerprint
   253f02d005384ad6214854740536219eabc06082a01402c98d71a6d9b2e84f02).
   Every beta from 6.1 on MUST share this fingerprint — a changed
   fingerprint is a defect, not a normal install step. Before 6.1
   every CI run generated a fresh ephemeral debug key, so no beta
   installed over the previous one; 6.1 still needs
   uninstall-beta6-first (beta6's key was ephemeral). Say so
   plainly in the release notes when it ever happens again.
