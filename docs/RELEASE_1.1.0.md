# DSH Mobile 1.1.0 – release notes and acceptance record

DSH Mobile 1.1.0 adds verified compatibility with DeepSeek Harness `0.3.0-rc.5` and `0.4.0-rc.1`, model and effort choice for a new chat, a chat statistics screen, tappable web and e-mail links and a "Rate on RuStore" item in Settings. Upgrade the Android app and companion host plugin together. The relay is unchanged since 0.9.2.

## Versions

| Component | Release identity |
|---|---|
| Android | `1.1.0`, `versionCode 22` |
| Host plugin | `1.1.0` |
| Relay | unchanged from `0.9.2` (`0.2.0`) |
| License | `GNU GPL-3.0-or-later`, unchanged |

Supported DeepSeek Harness versions: `0.2.0-rc.2`, `0.2.1-alpha.1`, `0.2.1-rc.5`, `0.2.2-rc.5`, `0.2.3-alpha.4`, `0.3.0-rc.1`, `0.3.0-rc.5`, `0.4.0-rc.1`. `0.3.0-rc.2` to `0.3.0-rc.4` were not run and are refused.

## Changes

### DeepSeek Harness 0.3.0-rc.5 and 0.4.0-rc.1 (host, installer, canary)

- Added both versions to the exact allowlist of the host, the installer and the remote setup script. No earlier version was removed.
- `0.4.0-rc.1` writes a new durable event, `environment/change`, in the first turn of every project chat. The host now knows it; otherwise each such chat would open as unsupported.
- `0.4.0-rc.1` removed the workspace folder path from the registry and allows several workspaces to start in one folder. The host now asks the registry which workspace owns a chat. Older versions keep the folder check.
- `0.4.0-rc.1` removed `SessionController.page()`. The host uses `events()`, the same read.
- Fixed model choice on `0.2.3-alpha.4` and later: the catalog moved to another DSH service, and host 1.0.0 did not find it, so the app hid the model menu.

### New chat with a chosen model (host, Android)

- The new-chat sheet offers a model and its reasoning effort. The chat is created, the model applied, and only then the first message is sent.
- If the model cannot be applied after the chat is created, the app reports an unclear result and does not repeat the command by itself.
- **The choice also becomes the DSH default on the computer.** DSH has no setting for one chat only in any inspected version, including `0.4.0-rc.1`. The app says so in the picker, in Russian and English. "Computer default" returns to creating a chat without a choice.
- The current effort is shown next to the model in the menu and the picker.

### Chat statistics (host, Android)

- ⋯ → "Chat statistics" shows context fill, tokens, cache hits, turns, steps, model and tool time, time to first token and reply speed. The host passes only validated numbers from DSH.
- For DeepSeek models a dollar mark shows peak hours. It is marked as approximate: the phone counts by the [published UTC schedule](https://api-docs.deepseek.com/quick_start/pricing) and does not know Chinese public holidays.
- Cost appears only if a pricing plugin in DSH reports it, because official DSH does not. Rates keep their precision: `$0.022` stays `$0.022`.

### Chat (Android)

- `http`, `https` and `mailto` links in replies open in the system app. `javascript:`, `intent:`, `content:`, `file:` and local paths stay plain text. If no app can open a link, the chat shows a message.
- A tap opens a link only on the link itself, not on the words beside it. A long press opens the message menu there too.
- A tap on a message no longer flashes.
- Questions answered earlier no longer return as cards when a chat opens. The confirmation of a fresh answer survives screen rotation.

### Settings, demo and setup

- New "About" section with the version and "Rate on RuStore". It opens the store page; there is no pop-up, tracking or new permission.
- The offline demo keeps its chats and answers when the screen rotates and shows sample statistics.
- Setup accepts OpenSSL 4 along with OpenSSL 3 and finds it inside current Git for Windows. Host 1.0.0 refused OpenSSL 4, so a fresh setup with current Git failed with `openssl_required`.

### Not included

- Opening local files of the computer from links in a chat. The proposed route could read files outside the project.
- The viewer for presented files and Agent Teams.

### Contributors

The model picker, statistics, question handling and links are based on pull requests 2, 4, 5, 6 and 7 by [Nail Tabeyev](https://github.com/yesihaveidea).

## Artifacts

The release contains `dsh-mobile-1.1.0.apk`, `dsh-mobile-host-1.1.0.zip` and a `.sha256` file for each. Take all four from the same release and compare the hashes before installation.

APK signing certificate SHA-256 (unchanged since 0.4.0): `F9080C63B49A0BDE6B74AA2ADF7E9531D6C4F305978A24D3F5D271A39F1B7B95`.

## Upgrade

- Upgrade the Android app (`1.1.0`, `versionCode 22`) and the host plugin (`1.1.0`) together. An older app keeps working with the new host but does not show the new features.
- If you also update DeepSeek Harness, update it first and then the plugin: the installer reads `dsh --version` and records it. After a later DSH update run the installer again.
- Install the APK over 1.0.0. The signing certificate is the same, so the pairing stays.
- No relay update is required.

## Verification

| Gate | Result |
|---|---|
| DSH `0.2.2-rc.5`, `0.2.3-alpha.4`, `0.3.0-rc.1`, `0.3.0-rc.5` | Isolated installed runtimes: `typecheck.mjs` 0 diagnostics; full canary **28/28**; `--registry-check` **24/24**; phone canary **13/13**; 0 network/subprocess/outside writes. |
| DSH `0.4.0-rc.1` | The same, with `--registry-check` **27/27**: three more checks for the new event, shared folders and a moved session. |
| Host plugin `1.1.0` | `npm run check`: 397 pass, 0 fail (7 optional external-Cordis tests skipped) with OpenSSL 4.1.0; certificate and relay tests also with OpenSSL 3.5.9; `tools/install-host.test.ps1`: 28 passed. |
| Relay | `npm test`: **19 pass, 0 fail**. |
| Release tooling | `install-host.test.ps1`, `mobile-remote-setup.test.ps1`, `android-release.test.ps1`: PASS; `release_workflow_test.py`: **6 OK**; `node --test tools/*.test.mjs tools/dsh-canary/*.test.mjs`: **20/20** with `0.3.0-rc.5` and with `0.4.0-rc.1`. |
| Android `1.1.0` | 609 unit tests (98 suites), 0 failures; `lintRelease`: 0 errors, 28 warnings; debug build with the same 9 allowlisted permissions. |
| Emulator | Android 16 (API 36) with the debug build. Against a real isolated DSH `0.4.0-rc.1` with a synthetic model: pairing, chat list, a chat with a chosen model, a live reply, statistics, rotation. In the offline demo: answer to a question and rotation, links, both themes, both languages, the RuStore link. |

Not covered by this record:

- A physical phone. The last check on a real device was made for 1.0.0.
- An external model: the canary model is synthetic.
- Four optional tests with an external Cordis fail on DSH `0.2.2-rc.5` and later, because their test graph is older than these versions. They are skipped in the normal run, and the phone canary checks the same behavior on every version above.
