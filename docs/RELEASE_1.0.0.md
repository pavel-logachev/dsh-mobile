# DSH Mobile 1.0.0 – release notes and acceptance record

DSH Mobile 1.0.0 adds verified compatibility with DeepSeek Harness `0.2.2-rc.5`, `0.2.3-alpha.4` and `0.3.0-rc.1`, bundles local offline speech-to-text (`tinyasr`) for task dictation, introduces a refined 1.0 visual design with a new monogram icon and syntax-highlighted code blocks, adds a one-tap offline interactive demo mode, and switches the project license to GNU GPL-3.0-or-later. Upgrade the Android app and companion host plugin together. The relay is unchanged since 0.9.2.

## Versions and license

| Component | Release identity |
|---|---|
| Android | `1.0.0`, `versionCode 21` |
| Host plugin | `1.0.0` |
| Relay | unchanged from `0.9.2` (`0.2.0`) |
| License | `GNU GPL-3.0-or-later` (changed from MIT due to bundled `tinyasr`) |

## Changes

### DeepSeek Harness 0.2.2 – 0.3.0 compatibility (host, canary)

- Added `0.2.2-rc.5`, `0.2.3-alpha.4` and `0.3.0-rc.1` to the host compatibility allowlist alongside `0.2.0-rc.2`, `0.2.1-alpha.1` and `0.2.1-rc.5`.
- Recognized the three non-surface durable events introduced in DSH 0.2.2–0.3.0 (`team/mode`, `action-cards/decision`, `workspace-root/change`) in `KNOWN_LOG_TYPES` so sessions containing them render cleanly instead of failing closed as unsupported.
- Updated `tools/dsh-canary/` (`composition.mjs`, `checks.mjs`, `deterministic.mts`, `subagent-checks.mjs`, `registry-checks.mjs`) to compose and verify both DSH 0.2.1–0.2.2 and DSH 0.2.3–0.3.0 runtimes (`dsh-tool-executor-native` / `dsh-tool-registry-native`, `dsh-session-store` + `dsh-session-data-persisted`, `dsh-api-gateway`, Cordis 4.1/4.2).
- Verified all three new DSH versions independently on isolated installed runtimes: `typecheck.mjs` 0 diagnostics, full isolated canary **25/25**, `--registry-check` **23/23**, 0 network/subprocess/outside writes, clean disposal.

### Bundled offline voice input (Android, native)

- Integrated Telegram's pure-Rust `tinyasr` engine via a reproducible JNI bridge (`native/tinyasr-android`) compiled with 16 KB page alignment for `arm64-v8a`, `armeabi-v7a` (with NEON) and `x86_64`.
- Bundled the `en-ru-uk` speech model and Silero VAD directly inside the APK (`assets/tinyasr/`, automatically unpacked from the repository `.gz` sources by AAPT2 and stored with standard APK DEFLATE compression, keeping the universal APK at 39.19 MB).
- Added on-device voice dictation controls (`VoiceMicButton`, `VoiceRecordingPanel` with live 5-bar waveform, on-demand `RECORD_AUDIO` permission rationale) to both the chat composer and the new-chat sheet.
- Audio is captured in memory at 16 kHz mono PCM, processed strictly on the phone CPU and never uploaded to external servers.

### Visual overhaul, icon and UX polish (Android)

- Replaced the launcher, Android 13+ monochrome, 24 dp notification small icon (`ic_notification_dsh`) and 512x512 store asset (`docs/assets/dsh-mobile-icon-512.png`) with the 1.0 geometric monogram **D** + emerald online signal dot (`#28C878`) on deep carbon black (`#0C0D10`).
- Added zero-dependency syntax highlighting (`CodeHighlighter`) for Kotlin, Java, JavaScript/TypeScript, Python, Rust, Bash/Shell, SQL, JSON/YAML and Diff inside Markdown fenced code blocks, with dedicated light and dark palettes and styled code headers.
- Redesigned agent question blocks (`QuestionBlock`) with bordered option cards, active selection feedback, emerald "Recommended" badge and compact navigation actions.
- Added pinned project tabs (long-press to pin/unpin), unread reply indicators ("New reply") and highlighted surface cards for chats in the "Working now" section.
- Added distinct borders and elevation to dark-theme dropdown menus and queued message cards.
- Fixed multiline quote vertical bar height in `MarkdownRenderer`.

### Offline interactive demo mode and privacy policy (Android, docs)

- Added a one-tap "Try interactive demo" button on the pairing screen and in Settings (`OfflineDemoRepository`, without clearing any existing host pairing) with sample projects, active chats, syntax-highlighted code, an interactive agent question, simulated task execution and working local voice dictation, plus "Exit demo" in Settings.
- Added privacy policies in Russian ([`docs/PRIVACY_POLICY.ru.md`](PRIVACY_POLICY.ru.md)) and English ([`docs/PRIVACY_POLICY.md`](PRIVACY_POLICY.md)), plus RuStore publication materials ([`docs/RUSTORE.md`](RUSTORE.md)).

### Reliability and lint fixes (Android)

- Replaced `scheduleAtFixedRate` with `scheduleWithFixedDelay` in `RelayLoopbackProxy` to prevent watchdog burst storms after Android Doze or process wakeups.
- Fixed `AutoboxingStateCreation` in `MobileViewModel` (`mutableLongStateOf`).
- Cleaned up `UseKtx` warnings, removed unused string resources and resolved composable `ModifierParameter` ordering.

## Artifacts and provenance

| Artifact | Size | SHA-256 |
|---|---|---|
| `dsh-mobile-1.0.0.apk` | 41,093,290 bytes (39.19 MB) | `a0c1ef86541d42aca4a929861e3bf0990e275b46c60f452e81d9f93e7a65331e` |
| `dsh-mobile-host-1.0.0.zip` | 244,143 bytes | `5ede370a12977fa7729087927215e15e1993827fbd237c0086511c5c4227d598` |

APK signing certificate SHA-256 (unchanged since 0.4.0): `F9080C63B49A0BDE6B74AA2ADF7E9531D6C4F305978A24D3F5D271A39F1B7B95`.

## Upgrade

- Upgrade the Android app (`1.0.0`, `versionCode 21`) and host plugin (`1.0.0`) together.
- The signed APK keeps the same release signing certificate (`SHA-256: F9080C63B49A0BDE6B74AA2ADF7E9531D6C4F305978A24D3F5D271A39F1B7B95`), so installing over 0.9.x preserves existing pairing.
- No relay update is required.

## Verification

| Gate | Result |
|---|---|
| DSH `0.2.2-rc.5` isolated canary | `typecheck.mjs`: 0 diagnostics; full canary: **25/25**; `--registry-check`: **23/23**; 0 network/subprocess/outside writes. |
| DSH `0.2.3-alpha.4` isolated canary | `typecheck.mjs`: 0 diagnostics; full canary: **25/25**; `--registry-check`: **23/23**; 0 network/subprocess/outside writes. |
| DSH `0.3.0-rc.1` isolated canary | `typecheck.mjs`: 0 diagnostics; full canary: **25/25**; `--registry-check`: **23/23**; 0 network/subprocess/outside writes. |
| Host plugin `1.0.0` | `npm run check`: **381 pass, 0 fail** (7 optional external-Cordis tests skipped); `tools/install-host.test.ps1`: PASS (byte-reproducible `dsh-mobile-host-1.0.0.zip`). |
| Relay | `npm test`: **19 pass, 0 fail**. |
| Release tooling & CI guards | `tools/android-release.test.ps1`: PASS; `.github/tests/release_workflow_test.py`: PASS. |
| Native voice engine (`tinyasr`) | Built & staged `libdsh_tinyasr.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64` with 16 KB page alignment + `en-ru-uk.tzf.gz` + `silero_vad.onnx.gz`. |
| Android `1.0.0` | `:app:testDebugUnitTest`: **560 tests, 90 suites, 0 failures**; `:app:lintRelease`: **0 errors, 26 warnings**; signed release APK (`tools/android-release.ps1`): **39.19 MB** universal APK, 16 KB page alignment verified, v2/v3 signed with release certificate `F9080C63…7B95`, 9 allowlisted permissions verified with `aapt2`. |
| Physical phone | OnePlus `CPH2747`, Android 17 (ARM64): `install -r` over `0.9.3` preserved pairing (135 ms warm start), rendered new monogram icon, verified project pinning, Kotlin/Diff syntax highlighting, agent-question cards, dark dropdown border, and live on-device Russian speech recognition via `libdsh_tinyasr.so` with streaming preview and composer insertion (0 crashes). |
