<picture><source media="(max-width: 767px)" srcset="docs/assets/dsh-mobile-banner-mobile.png"><img src="docs/assets/dsh-mobile-banner.png" alt="DSH Mobile 1.1.0 for Android: a reply with code, the chat list and chat statistics on the phone. The agent works on the computer."></picture>

# DSH Mobile

Case study on the website: <https://logachev.net/projects/#case-dsh-mobile> · Technical write-ups (in Russian) on Habr: [the plugin and pairing](https://habr.com/ru/articles/1099110/)

[![Latest release](https://img.shields.io/github/v/release/pavel-logachev/dsh-mobile?style=flat-square&labelColor=0b0f14&label=release&color=00E599)](https://github.com/pavel-logachev/dsh-mobile/releases/latest) [![RuStore](https://img.shields.io/badge/RuStore-available-0077ff?style=flat-square&labelColor=0b0f14)](https://www.rustore.ru/catalog/app/dev.dshmobile.app) [![CI checks](https://img.shields.io/github/actions/workflow/status/pavel-logachev/dsh-mobile/ci.yml?branch=main&style=flat-square&labelColor=0b0f14&label=CI)](https://github.com/pavel-logachev/dsh-mobile/actions/workflows/ci.yml) [![License](https://img.shields.io/github/license/pavel-logachev/dsh-mobile?style=flat-square&labelColor=0b0f14&label=license&color=7f99ad)](<LICENSE>)

English | [Русский](README.ru.md)

**Your [DeepSeek Harness](https://github.com/deepseek-ai/deepseek-harness) agent runs on your computer. From your Android phone you assign tasks by text or offline voice, attach photos and files, read syntax-highlighted replies in real time, answer the agent's questions and get an “Answer ready” notification.**

[Install from RuStore](https://www.rustore.ru/catalog/app/dev.dshmobile.app) · [Download 1.1.0 APK](https://github.com/pavel-logachev/dsh-mobile/releases/tag/v1.1.0) · [Release notes](<docs/RELEASE_1.1.0.md>) · [Installation](#installation) · [Architecture](#how-it-works) · [Security](#security) · [Privacy](<docs/PRIVACY_POLICY.md>)

> An unofficial project by Pavel Logachev. Developed independently of DeepSeek.

Android 8.0+ · QR code pairing · Wi‑Fi or Tailscale

Models, tools and subscriptions stay on the computer. DSH Mobile has no cloud server.

## What's new in 1.1.0

The current release is **1.1.0**: app 1.1.0 (versionCode 22) and companion plugin 1.1.0. The relay has not changed since 0.9.2. Upgrade the app and the plugin together.

- **DeepSeek Harness 0.3.0-rc.5 and 0.4.0-rc.1.** Both are verified on the real runtimes, and all earlier supported versions stay. The 1.0.0 installer refuses them. [Evidence matrix](<docs/DSH_CANARY.md#compatibility-evidence>).
- **Model and effort for a new chat.** Pick them in the new-chat sheet. The choice belongs to that chat, and the default on the computer stays as it was. DSH 0.2.0 and 0.2.1 cannot do this: there the default changes too, and the app says so next to the choice. Changing a model works again on DSH 0.2.3 – 0.3.0.
- **Chat statistics.** Context fill, tokens, cache hits, turns, steps, timing and reply speed, in the ⋯ menu. For DeepSeek models a dollar mark shows peak hours: approximately, by the UTC schedule, without Chinese public holidays. Cost appears only if a pricing plugin in your DSH reports it.
- **Links open.** Web and e-mail links in replies are tappable. Local files, scripts and app links stay plain text.
- **Calmer chats.** Questions you answered earlier no longer come back as cards, and the confirmation of a fresh answer survives screen rotation. A tap on a message no longer flashes.
- **Current Git for Windows works.** Setup accepts OpenSSL 4, which Git for Windows now ships, along with OpenSSL 3.
- **“Rate on RuStore” in Settings.** A plain link: no pop-ups, no tracking, no new permissions.

The model picker, statistics, quieter questions and links are based on contributions by [Nail Tabeyev](https://github.com/yesihaveidea).

<details>
<summary>Previous releases</summary>

**1.0.0**

- **DeepSeek Harness 0.2.2 – 0.3.0 compatibility.** Added verified support for `0.2.2-rc.5`, `0.2.3-alpha.4` and `0.3.0-rc.1` alongside `0.2.0-rc.2`, `0.2.1-alpha.1` and `0.2.1-rc.5`. Each new runtime passed 25/25 full isolated canary checks and 23/23 registry checks. [Evidence matrix](<docs/DSH_CANARY.md#compatibility-evidence>).
- **Bundled offline voice input (`tinyasr`).** Dictate tasks directly in chat or when starting a new chat. Telegram's pure-Rust `tinyasr` model (`en-ru-uk`) and Silero VAD are bundled inside the APK and run strictly on the phone CPU with zero cloud uploads.
- **1.0 visual overhaul and monogram icon.** New geometric **D** monogram with an emerald online signal dot across the launcher, Android 13+ monochrome icon and notifications. Zero-dependency syntax highlighting in Markdown code blocks (including diff), redesigned selectable agent-question cards, pinned project tabs (long-press), unread reply badges and highlighted "Working now" cards.
- **One-tap offline interactive demo.** Tap "Try interactive demo" on the pairing screen to explore chats, syntax-highlighted replies, agent questions and local voice dictation without pairing a desktop computer.
- **License change to GPL-3.0.** The repository license changed from MIT to [GNU GPL-3.0-or-later](<LICENSE>) to match the bundled `tinyasr` engine.
- **Reliability fixes.** Replaced fixed-rate watchdog scheduling in `RelayLoopbackProxy` with fixed-delay scheduling to prevent timer storms after Doze wakeups, and fixed multiline Markdown quote bars.

**0.9.3** (8 November 2026)

- The "Waiting for the task result" notification now also clears when a task fails or you stop it. A stop you make yourself clears it silently, without an error alert.
- Fixed a "No connection" hang seen on Android 17: the app could treat itself as hidden while it was open, and "Reconnect" did nothing until restart. "Reconnect" now always starts a fresh round of attempts, even after automatic retries ran out.
- The chat no longer jumps while you send a message or the reply is streaming.
- A new "Working now" section at the top of the chat list shows chats with a running task, running subagents or a question waiting for you.
- After Stop, the "Sending…" card disappears as soon as the computer confirms the stop. Previously it stayed for 1–2 minutes.
- Chat search matches only your messages and the agent's replies. The app explains why it needs notifications before the first system prompt.

**0.9.2 and 0.9.1**

- Removing a task from the queue ends its watch with the `rejected` status instead of a stuck "Waiting for the result".
- Image sending is fixed, including large photos through a relay. Attachment uploads get a 120 s timeout, and HEIF/HEIC photos are converted to JPEG on Android 9+.
- Your answer to an agent question is kept after a DSH restart. Removing a message from the queue no longer shows a false error.

**0.9.0**

- Notifications now follow phone-started tasks: completion, failure and needs-answer through `GET /v1/sessions/{id}/prompt-outcomes` and capability `promptOutcomes`. No permanent idle connection notification or coverage banner. The old feed is retired: older apps report notifications unavailable on the new host, so upgrade both components together.
- Turn errors are shown in chat. Recovery hold/witness and `recovery-status`, `recovery-hold`, `recovery-release --new-epoch` support operator reconciliation, not exactly-once execution.
- At most 32 unsettled host dispatches; overflow is refused before admission. A ten-minute post-admission deadline settles as `uncertain`, without automatic replay.
- Network return wakes reconnect; online status follows the first authorized index page. Chat opens stream-first without an initial full GET; the first nonempty text is published immediately, with subsequent updates still throttled.
- DSH `0.2.1-rc.5` passed the full isolated canary: **25 checks**. [Evidence matrix](<docs/DSH_CANARY.md#compatibility-evidence>).

</details>

## What you can do from your phone

- **Open chats from all projects.** Search chats, filter by project and long-press a project tab to pin it to the front. The project list follows the DSH sidebar and updates without re-pairing.
- **Assign tasks by text or offline voice.** Pick a project and a preset and write or dictate the task right away: the bundled `tinyasr` engine recognizes Russian, English and Ukrainian speech completely on-device without sending audio to any server. You can also choose the model and its reasoning effort for the new chat.
- **Send photos and files.** A shot from the camera, photos through the system photo picker (Photo Picker), files through the system file picker. Uploading starts as soon as you pick them. One message can carry up to 20 attachments with a total size of up to 200 MiB, each file up to 20 MiB. The agent receives PNG, JPEG, WebP and GIF images as images; files are handed to the DSH attachment store at the moment of sending. Unsent uploads expire on the computer after 10 minutes and never reach DSH.
- **Read the reply in real time.** Markdown, tables, code blocks with a copy button, tappable web and e-mail links. Images from messages appear right in the conversation; tap one to open a full-screen viewer where you can zoom in, send it via Share or save it. Files from messages can be downloaded – up to 20 MiB. Service events are collapsed into an “Agent activity” line – the full text opens on tap. A long compacted chat whose older history cannot be restored within the limits opens with the latest messages and a note that the history is truncated.
- **Add messages and steer while the agent works.** By default a message joins the DSH queue and reaches the agent on its next turn. “Steer” delivers it at the agent's next step without stopping the current turn: hold the send button or tap ↳ on a queued message. You can also remove a message from the queue.
- **Answer the agent's questions.** Pick one or more options, write your own answer or skip the question. The option the agent recommends is marked but not preselected. Approvals of agent actions stay on the computer.
- **Rename a chat and change its model.** Both actions are in the ⋯ menu. The new model applies from the next model request, possibly as early as the next step of the running turn; a request that is already in progress is not switched. The choice belongs to this chat; only DSH 0.2.0 and 0.2.1 also make it the default for new chats.
- **See what a chat has used.** “Chat statistics” in the ⋯ menu shows context fill, tokens, cache hits, turns, steps, timing and reply speed.
- **Stop a run.** A separate Stop button asks for confirmation.
- **Get notifications for your tasks.** One local switch enables watches for phone-started tasks when the host publishes `promptOutcomes`. Completion, failure and needs-answer alerts open the corresponding chat; a final outcome replaces its waiting alert. Android channels control sound. Desktop-started tasks are not automatically watched. [Contract and limits](<docs/NOTIFICATIONS_0.9.md>).
- **Come back to the conversation.** Message search, a draft for each chat and copying with a long press.

Features are available only when the host reports their capability. Use the app and the plugin from the same release; the old notification feed is not a fallback. Attachments, queue/steer, question answers, rename, model choice, chat statistics and file downloads remain available.

The theme follows the system one; you can also choose light or dark manually. The interface is in Russian and English: the language follows the system or is chosen in the app settings. Large font sizes are supported.

<picture><source media="(max-width: 767px)" srcset="docs/assets/dsh-mobile-screens-mobile.png"><img src="docs/assets/dsh-mobile-screens.png" alt="Three DSH Mobile 1.1.0 screens: a new chat with a chosen model and effort, chat statistics, and an agent question card."></picture>

The screenshots were taken in an Android 16 emulator in the built-in offline demo with synthetic data. You can open the same screens without a computer: tap “Try interactive demo”. They contain no real chats or connected models.

## Screenshots (1.1.0)

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/1.1/chats.png" width="320" alt="Chat list with a running task, a question that waits for a decision and a new reply"><br>
      <sub><b>Chats and Working now.</b> Running tasks and questions that wait for you are on top.</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/1.1/chat-code.png" width="320" alt="Reply with highlighted Kotlin and diff code, a table and a link"><br>
      <sub><b>Code, tables and links.</b> Kotlin and diff highlighting, a copy button and tappable web links.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/1.1/menu.png" width="320" alt="Chat menu with the current model and effort and the chat statistics item"><br>
      <sub><b>Chat menu.</b> The current model and effort, chat statistics, rename and search.</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/1.1/effort.png" width="320" alt="Reasoning effort choice for DeepSeek-V4-Pro: default, Off, Low, High and Max"><br>
      <sub><b>Model and effort.</b> For a new chat or an existing one. The choice stays in that chat.</sub>
    </td>
  </tr>
</table>

## How it works

A companion plugin is installed on the computer. It opens a narrow API to the paired phone over a secure connection but does not expose the DSH web interface to the outside.

```text
Android app
  │ HTTPS over Wi‑Fi or Tailscale
  │ or through your own relay
  ▼
Companion plugin inside DSH
  │
  ▼
Your projects and agents on the computer
```

The phone is only a client: the agent keeps working after you close the app. The main conversation history is stored in DSH on the computer.

The Android client is written in Kotlin and Jetpack Compose; the plugin runs on Node.js. Your own relay is an optional way to connect; the project does not provide a shared public relay.

## Installation

You can hand the detailed [setup guide](<docs/SETUP.md>) to your DSH agent. It contains environment checks, commands and separate approval of the installation, access rights and activation.

1. **Check the requirements.**

   Computer: Windows, DeepSeek Harness `0.2.0-rc.2`, `0.2.1-alpha.1`, `0.2.1-rc.5`, `0.2.2-rc.5`, `0.2.3-alpha.4`, `0.3.0-rc.1`, `0.3.0-rc.5` or `0.4.0-rc.1`, Node.js 24.x, OpenSSL 3 or 4. Versions from `0.2.2-rc.5` on were run for this release on real isolated runtimes; the three older ones rest on earlier runs; `0.2.1-rc.4` stays unsupported. [Evidence limits](<docs/DSH_CANARY.md#compatibility-evidence>). Phone: Android 8.0+. DSH itself must run on Node 24, not just a suitable executable on PATH.

2. **Download and verify the release files.**

   Open the [latest release](https://github.com/pavel-logachev/dsh-mobile/releases/latest) (now [1.1.0](https://github.com/pavel-logachev/dsh-mobile/releases/tag/v1.1.0)). Download the signed APK, the host ZIP and both SHA-256 files from the same release; do not mix files from different releases. In older releases, `UNSIGNED-verification.apk` is verification evidence, not an installable download.

   Specify the absolute paths to the downloaded files and compare the hashes with the `.sha256` files. If they do not match, stop.

   ```powershell
   $zip = '<ABSOLUTE_DOWNLOADED_HOST_ZIP>'
   $apk = '<ABSOLUTE_DOWNLOADED_SIGNED_APK>'
   (Get-FileHash -LiteralPath $zip -Algorithm SHA256).Hash.ToLowerInvariant()
   (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
   # Compare exactly with the release's .sha256 files. A mismatch means STOP.
   ```

3. **Prepare the plugin on the computer.**

   First find the DSH folder. DSH uses `DSH_HOME`, or `~/.dsh` if this variable is not set. If your launcher sets another folder, assign it to `$dshHome` yourself.

   ```powershell
   $dshHome = if ($env:DSH_HOME) { $env:DSH_HOME } else { Join-Path $env:USERPROFILE '.dsh' }
   Test-Path (Join-Path $dshHome 'profiles/web/package.json')
   # True is required. False: start the DSH web interface once, or correct $dshHome.
   ```

   Extract the [installer](<tools/install-host.ps1>) from the archive and read it. In the commands below, replace the placeholders: the path to the script and the computer's address on your home network or in Tailscale. If you do not need an additional address, remove the second element of the array.

   ```powershell
   $installer = '<ABSOLUTE_REVIEWED_INSTALL_HOST_PS1>'
   $hosts = @('<ACTUAL_PRIMARY_LAN_OR_TAILSCALE_HOST>', '<OPTIONAL_ADDITIONAL_SAN>')
   # Remove the second element if not needed. Substitute approved real values locally.
   & $installer -ZipPath $zip -Hosts $hosts -DshHome $dshHome -WhatIf
   & $installer -ZipPath $zip -Hosts $hosts -DshHome $dshHome
   ```

   This step prepares the files and configuration but does not yet connect the plugin to DSH.

4. **Activate the plugin.**

   After reviewing the proposed changes:

   ```powershell
   & $installer -ZipPath $zip -Hosts $hosts -DshHome $dshHome -Activate
   ```

   The installer does not restart DSH. If the plugin has not started, follow the troubleshooting steps in the [guide](<docs/SETUP.md>): a restart may be needed, but it is approved separately.

   If home Wi‑Fi needs a Windows Firewall rule, add it only with the owner's consent and only for the private network. The installer does not change the firewall automatically.

5. **Install the APK on the phone.**

   Allow Android to install apps from the chosen source. Turn this permission off after installation.

6. **Pair the phone with a QR code.**

   On the computer, specify the directory of the installed plugin version and check the configuration:

   ```powershell
   $plugin = '<EXACT_LOCALAPPDATA_DSHMOBILE_PLUGIN_VERSION_DIRECTORY>'
   $cli = Join-Path $plugin 'dist/cli.js'
   $config = Join-Path $env:LOCALAPPDATA 'DSHMobile/host/host.json'
   node $cli verify-config --config $config
   ```

   Then choose **one** pairing command. Read-only access to all current and future projects:

   ```powershell
   node $cli pair --config $config --read all --ttl 300 --qr
   ```

   Or read access **and running tasks** in all of these projects – only if you agree to give the phone these rights:

   ```powershell
   node $cli pair --config $config --read all --execute all --ttl 300 --qr
   ```

   In the app, tap “Scan QR code”, check the computer's address and the certificate fingerprint, then confirm pairing. The code is recognized without a network and without Google services. Apart from this, the camera is used only when you take a photo for a message.

**To use it away from home,** install Tailscale on the computer and the phone, connect both to your Tailscale network and specify the computer's name when preparing the plugin. You do not need to open a port on your router. The alternative is [your own relay on a VPS](<docs/RELAY_DEPLOYMENT.md>).

**Upgrading to 1.1.0:** if you also update DSH, update it first and then the plugin, because the installer reads the DSH version and records it. After any later DSH update run the installer again. Upgrade app and host together after verifying signatures and hashes. An APK update must retain the signing certificate; do not uninstall to bypass a signature mismatch. Use the reviewed host installer with `-Upgrade -Activate`: it unmounts the old plugin, waits for listener closure and mounts the whole immutable build. A DSH restart needs separate approval because it ends running turns. Keep a private state backup and follow [upgrade/rollback instructions](<docs/SETUP.md#10-upgrade-rollback-revoke-and-uninstall>) and [release notes](<docs/RELEASE_1.1.0.md#upgrade>). The 1.1.0 APK uses the same release signing certificate as 1.0.0, so an update keeps the pairing. The relay does not need an update.

## Security

- **Agent permissions stay the same.** The plugin runs inside DSH with its permissions. Project filtering is not a sandbox: an agent can do the same from the phone as from the computer. Give the right to run tasks only to trusted devices.
- **The invitation is a secret.** The QR code is single-use and valid for no more than 15 minutes. Do not publish it, send it to a chat or save it in shared logs. Pairing checks the computer's certificate, its validity period, the address and the pinned fingerprint.
- **Provider keys are not sent to the phone.** Pairing data is protected by Android Keystore and excluded from backups. The plugin's private files on Windows are accessible only to the owner of the user account.
- **Revoke a lost phone on the computer.** Signing out of the app locally deletes the pairing data from the phone but does not revoke access on the DSH side.
- **Notifications do not contain the completed answer.** Failure alerts may include a short summary; lock-screen content is private. Chat names use a localized fallback without fetching a transcript. [Details](<docs/NOTIFICATIONS_0.9.md#durable-watch-and-notification-state>).
- **The relay does not see chat contents.** It forwards encrypted traffic but sees IP addresses, timing and the amount of data transferred.

Do not expose the DSH web port to the outside and do not disable TLS verification. Details are in the [security overview](<docs/SECURITY.md>).

## Building from source

From the repository root, in PowerShell:

```powershell
cd host;  npm ci; npm ci --prefix ../relay; npm run check   # companion plugin, Node 24; the tests need the neighboring relay
cd ..\android
powershell -NoProfile -ExecutionPolicy Bypass -Command "& ../tools/android-build.ps1 -Tasks ':app:assembleDebug', ':app:testDebugUnitTest', ':app:lintDebug'"
```

JDK 21 is recommended; the Windows helper also supports JDK 17. You need Android SDK platform 36 and build-tools 36.0.0.

A regular release build of the APK is unsigned and cannot be installed as is. Building, packaging the plugin and signing with your own key are described in the [build guide](<docs/BUILD.md>) and the [APK release guide](<docs/ANDROID_RELEASE.md>).

## Release 1.1.0 checks

Full details are in the [release notes](<docs/RELEASE_1.1.0.md#verification>); checks of earlier releases are in their own notes.

| Component | What was checked |
|---|---|
| DSH `0.2.2-rc.5`, `0.2.3-alpha.4`, `0.3.0-rc.1`, `0.3.0-rc.5`, `0.4.0-rc.1` | Isolated installed runtimes: `typecheck.mjs` 0 diagnostics, full canary **31/31**, `--registry-check` **25/25** (**28/28** on `0.4.0-rc.1`), phone canary **13/13**, 0 network/subprocess/outside writes |
| Android 1.1.0 | 612 unit tests (98 suites), 0 failures; `lintRelease`: 0 errors, 28 warnings; debug build with the same 9 allowlisted permissions |
| Android emulator | Android 16: pairing, a chat with a chosen model, a live reply and statistics against a real isolated DSH `0.4.0-rc.1` with a synthetic model; links, rotation, both themes and languages in the offline demo |
| Plugin 1.1.0 | `npm run check`: 399 pass, 0 fail with OpenSSL 4.1.0; 7 more tests need an installed DSH and pass on each of the five versions above; certificate and relay tests also with OpenSSL 3.5.9; `tools/install-host.test.ps1`: 30 passed |
| Relay | 19/19, unchanged since 0.9.2 |

## Limitations

- **The computer and DSH must stay on.** The phone does not run an agent. One pairing targets one computer; the project list considers the first 100 registered projects.
- **This is intentionally a native subset, not desktop parity.** Plugin/skill management is not exposed. Action approvals stay on the desktop; they are distinct from answerable agent questions.
- **Known 0.9.3 limitations.** A very short task can finish before the waiting notification appears; the answer alert still arrives. Answers to agent questions are shown in a block after all messages, not at their place in time. [Details](<docs/RELEASE_0.9.3.md#known-limitations>).
- **Notifications are best effort, without FCM/UnifiedPush.** There is no idle service/permanent connection notification or coverage banner. A pending phone task still uses an FGS: its notification cannot be guaranteed invisible on all OEMs. Valid watches/outbox restore after process death and unlocked reboot subject to pairing, permission and OS guards. After force-stop, launch the app manually. Doze, battery saving, offline devices, 24-hour expiry or eviction from the 32-watch bound can prevent delivery. [Exact limits](<docs/NOTIFICATIONS_0.9.md>).
- **Offline content is a bounded stale/read-only cache.** At most 8 snapshots, 3500 KiB of serialized snapshot UTF-8, 24-hour age, each snapshot at most 2 MiB; the index is bounded separately. Cache is not authorization, command reconciliation or a full archive. Fresh snapshots contain at most 100 messages/2 MiB; older-history recovery is bounded to 16 pages/16 MiB. Upstream JSONL currently reads the whole log before those limits apply.
- **Updating DSH requires compatibility verification.** Setup may fill the version from `dsh --version`; the runtime plugin checks the configured declaration, not the installed version. Only the exact [matrix entries](<docs/DSH_CANARY.md#compatibility-evidence>) are supported.
- **A dropped connection does not prove non-delivery.** Automatic retry requires transport proof that **request headers** were not sent: at most three attempts with the same requestId. Never automatically resend after admission; a lost response or receipt404 never proves non-execution. A proven not-sent failure keeps the draft and offers manual Retry; for `uncertain`, inspect DSH first.
- **Recovery is not exactly-once.** A witness detects only provable local rollback. Missing/rolled-back DB and witness require a manual hold before reopening admission. Epoch is an operator decision record, not client-visible fencing: after release a lost requestId can be admitted as new. [Procedure](<docs/SETUP.md#restoring-the-command-ledger-from-a-backup>).

### Does the name require a DeepSeek model or subscription?

No. DSH Mobile is a companion to the DeepSeek Harness host, not a purchase of a particular DeepSeek model or plan. Models, providers and billing stay on the computer.

## Documentation

- [Installation, upgrade and removal](<docs/SETUP.md>)
- [Release notes 1.1.0](<docs/RELEASE_1.1.0.md>) and [all releases](https://github.com/pavel-logachev/dsh-mobile/releases)
- [Privacy policy](<docs/PRIVACY_POLICY.md>) ([Русский](<docs/PRIVACY_POLICY.ru.md>))
- [Architecture](<docs/ARCHITECTURE.md>)
- [Mobile client protocol](<docs/PROTOCOL.md>)
- [Security](<docs/SECURITY.md>)
- [DSH integration](<docs/DSH_INTEGRATION.md>)
- [Deploying your own relay](<docs/RELAY_DEPLOYMENT.md>) and [its protocol](<docs/RELAY_PROTOCOL.md>)
- [Building from source](<docs/BUILD.md>)
- [Signing and releasing the Android APK](<docs/ANDROID_RELEASE.md>)
- [Contributing](<CONTRIBUTING.md>)

## Author

Built by [Pavel Logachev](https://github.com/pavel-logachev). I design and ship AI agents, websites, bots and mobile apps for business: [logachev.net](https://logachev.net/).

## License

[GNU GPL-3.0-or-later](<LICENSE>) © 2026 Pavel Logachev. Includes bundled [tinyasr](https://github.com/dkaraush/tinyasr) (GPL-3.0-or-later) and Silero VAD (MIT). Other third-party dependencies are distributed under their own licenses.
