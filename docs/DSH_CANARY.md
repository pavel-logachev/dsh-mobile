# Isolated real-DSH canary

This canary executes the **actual installed DSH SessionController** and the companion's in-process adapter, with a deterministic implementation of the official `LlmAdapter` interface. The full graph and registry-mode acceptance are verified against **0.2.1-rc.5**, **0.2.2-rc.5**, **0.2.3-alpha.4**, **0.3.0-rc.1**, **0.3.0-rc.5** and **0.4.0-rc.1**. The host also retains 0.2.0-rc.2 and 0.2.1-alpha.1 on historical canary evidence. rc.4 is excluded from the host allowlist without its own canary/live acceptance. See [compatibility evidence](#compatibility-evidence). It is not a replacement SessionController, RPC stub, or fixture host. Its model output is synthetic; it does not prove an external model, the user's running DSH profile, a production plugin mount, or physical-phone network acceptance.

## Compatibility evidence

| Host-supported DSH | Evidence and limit |
|---|---|
| `0.2.0-rc.2` | Historical full/registry isolated canaries, documented in `f7c35df` ([historical canary](https://github.com/pavel-logachev/dsh-mobile/blob/f7c35df/docs/DSH_CANARY.md)) and [BUILD](BUILD.md). Not rerun by later repairs. |
| `0.2.1-alpha.1` | Historical full/registry isolated canaries, documented in `f7c35df` and [BUILD](BUILD.md). Not rerun by later repairs. |
| `0.2.1-rc.5` | Repaired full isolated graph at `32eb825` (24 checks) and merged 0.9.0 durable-journal prompt-outcomes verification: **25 named checks** (7 controller + 6 subagents + 4 cold + 8 adapter). External model/physical phone are separate gates. |
| `0.2.2-rc.5` | Verified for 1.0.0 on isolated installed `0.2.2-rc.5` runtime (`dsh-tool-executor-native`, `dsh-api-gateway`, `team/mode` non-surface event): `typecheck.mjs` 0 diagnostics, full isolated canary **25/25** (0 network/subprocess/outside writes, clean disposal), `--registry-check` **23/23**. |
| `0.2.3-alpha.4` | Verified for 1.0.0 on isolated installed `0.2.3-alpha.4` runtime (`dsh-session-store` + `dsh-session-data-persisted`, `dsh-tool-registry-native`, `action-cards/decision` and `workspace-root/change` non-surface events, Cordis 4.2): `typecheck.mjs` 0 diagnostics, full isolated canary **25/25**, `--registry-check` **23/23**. |
| `0.3.0-rc.1` | Verified for 1.0.0 on isolated installed `0.3.0-rc.1` runtime (`dsh-session-store` + `dsh-session-data-persisted`, `dsh-tool-registry-native`, `action-cards/decision` and `workspace-root/change` non-surface events, Cordis 4.2): `typecheck.mjs` 0 diagnostics, full isolated canary **25/25**, `--registry-check` **23/23**. |
| `0.3.0-rc.5` | Verified for 1.1.0 on the isolated installed runtime (Cordis 4.2.1). Declarations of the session, workspace and workspace-registry controllers and the 65 known event types are the same as in `0.3.0-rc.1`. `typecheck.mjs` 0 diagnostics, full canary **31/31**, `--registry-check` **25/25**, phone canary **13/13**. |
| `0.4.0-rc.1` | Verified for 1.1.0 on the isolated installed runtime (Cordis 4.3.0). New durable event `environment/change`, `events` instead of `page`, environments instead of one workspace path (see below). `typecheck.mjs` 0 diagnostics, full canary **31/31**, `--registry-check` **28/28**, phone canary **13/13**. |

### Runs for 1.1.0

All runs used separately installed runtimes, 0 network attempts, 0 subprocesses, 0 writes outside the owned run, and ended with a disposed graph and removed synthetic state.

| DSH | Cordis | `typecheck.mjs` | Full `run.mjs` | `--registry-check` | Phone canary |
|---|---|---|---|---|---|
| `0.2.2-rc.5` | 4.1.0 | 0 diagnostics | 31/31 | 25/25 | 13/13 |
| `0.2.3-alpha.4` | 4.2.0 | 0 diagnostics | 31/31 | 25/25 | 13/13 |
| `0.3.0-rc.1` | 4.2.0 | 0 diagnostics | 31/31 | 25/25 | 13/13 |
| `0.3.0-rc.5` | 4.2.1 | 0 diagnostics | 31/31 | 25/25 | 13/13 |
| `0.4.0-rc.1` | 4.3.0 | 0 diagnostics | 31/31 | 28/28 | 13/13 |

`0.2.0-rc.2`, `0.2.1-alpha.1` and `0.2.1-rc.5` stay on their earlier evidence and were not rerun for 1.1.0. The phone canary is `host/test/phone-real-canary.mjs`: rename, model choice, queue and steer, questions, attachments and files against the real DSH services.

### What 0.4.0-rc.1 changed for the companion

- Every session started from a registered workspace now writes a durable `environment/change` event in its first turn. The host does not know how to skip an unknown required event, so without the new entry in its list of known events every such chat would open as unsupported.
- `SessionController.page()` is gone. `events(request, signal)` is the same read and has existed since 0.2.2; the host uses it when present and `page` otherwise.
- A workspace no longer has `path` or `status()`. It has a default environment, and the environment registry holds the main directory. Several workspaces may start in the same folder, so the host asks the registry which workspace owns a session instead of comparing folders. Host 1.0.0 answers `workspace_registry_unavailable` on this version.
- Compared with 0.3.0-rc.5, `SessionController` gains `forkSession` and `resumeQueue`, and `search` moves to the separate `dsh-session-search` package. Plain `fork` has existed since 0.2.2. The companion does not use any of them.

The runs also found an older defect: since `0.2.3-alpha.4` the model catalog lives in the `modelController` service, so host 1.0.0 did not offer model choice on `0.2.3-alpha.4` and `0.3.0-rc.1`. Host 1.1.0 reads the catalog from its actual owner, and the canary now checks it.

The earlier documentation admitted `0.2.1-rc.4` based on inspected similarity to rc.5, not a separate acceptance run. That is insufficient: the release host rejects rc.4. The canary runner accepts the same exact versions as the host. The repaired rc.5 graph/subagent API has not been rerun against the older runtimes. New entries require declarations/compiled implementation inspection and recorded isolated-canary or live-acceptance evidence, not method presence.

## Run

From the repository root, with Node 24 and the host dependencies/build supplied:

```powershell
node --test tools/dsh-canary/*.test.mjs
node tools/dsh-canary/typecheck.mjs
node tools/dsh-canary/run.mjs
```

Full mode requires `host/dist/dsh-adapter.js` from the coordinated host build. The canary does not build or modify host-owned files. `--controller-only` proves the official controller lifecycle and cold reads without importing the companion adapter; its receipt explicitly says the mobile adapter was not run.

The installation output anchor is `$HOME/Documents/DeepSeekHarness`, resolved before environment isolation. The default runtime is its `runtime` child. An explicit **read-only runtime source** can be supplied, including an inspected alpha build staged under the installation cache:

```powershell
node tools/dsh-canary/run.mjs --runtime-root '<installation>/runtime'
node tools/dsh-canary/typecheck.mjs '<installation>/runtime'
```

`DSH_MOBILE_CANARY_RUNTIME` selects the runtime for the scripts that take no option, the unit tests and the phone canary:

```powershell
$env:DSH_MOBILE_CANARY_RUNTIME = '<installation>/runtime'
node --test tools/dsh-canary/*.test.mjs
node host/test/phone-real-canary.mjs
```

The only output root is `<installation>/cache/dsh-mobile/canary`, **independent of `--runtime-root`**. Selecting `<installation>/cache/<staged-alpha>/runtime` does not create nested `cache/cache/...`; a normal canonical `--cache-root '<installation>/cache/dsh-mobile/canary'` remains valid. `--cache-root` may name that exact root, not an arbitrary directory or a sibling of an alternate runtime. A unique `run-*` child owns the synthetic home, JSONL sessions, storage, attachments, workspace and temporary files. All versions, including alpha runs, write receipts at `<installation>/cache/dsh-mobile/canary/run-<unique>/receipt.json`; use the actual `receiptPath` returned by each run, not a guessed historical staging path. Acceptance is bounded by `--timeout-ms` (default 45000, maximum 120000). Successful cleanup leaves only the synthetic receipt.

### Real registry-mode profile insertion

After building the host, run this **separate** automated acceptance mode:

```powershell
node --expose-internals tools/dsh-canary/run.mjs --registry-check --port 19446
```

It adds the actual installed Cordis Loader/Include, WorkspaceController, AgentPresetRegistry and one explicitly synthetic empty preset to the audited service graph. It writes a new owned profile patch under the overridden synthetic `DSH_HOME`, parses it with the installed `dsh-app-boot` patch reader (never calling `boot`/`loadProfile`), then mounts the companion as the last `insert` row via its built `file://.../host/dist/plugin.js` URL and private `configPath`. It never reads or modifies the owner's profile. Normal mode still forbids Loader and still has no preset registry.

The canary asserts that the companion and registry share a realm, the required services are active, `ctx.get('workspaceRegistry')` succeeds without companion inject, and repeated reads have different proxy references but the same `cordis.original` identity. It seeds three real registered workspaces and one real session per workspace, pairs a synthetic all-scope device, and checks authenticated HTTP workspace order/titles/UUIDs, per-workspace session lists, create/attachment in the real WorkspaceController baseline, requestId dedup, rename/reorder/archive, explicit registry lookup loss returning 503, and plugin/listener disposal. The lookup-loss fault injection uses the provider-owned Cordis `set` API; disposing the real registry provider instead also unloads the required SessionController/companion and closes the listener. Listing and creating chats makes no model call, and the run checks this. After that the mode makes four calls of the synthetic model: one turn of a registered chat and three subagent turns (`controllerCalls: 4` in the receipt). No external model is called. It does not exercise a relay or a physical phone.

`--expose-internals` is required **only for this mode**: the installed Loader's module loader otherwise imports a native fallback DLL into TEMP, which Windows pins until process exit and prevents in-process cleanup. The runner rejects a missing flag before creating state. This flag affects only the new canary process, not installed runtime files. Do not combine `--registry-check` with `--serve` or `--controller-only`.

## Why direct composition

The installed `sdk-minimal` template includes an external model adapter and shell/tool plugins. The normal base/profile graph also has live credential/account, configuration and telemetry services. A template name therefore cannot establish a credential-free canary.

The harness imports the installed official package exports and composes a new Cordis Context directly. It does not start the CLI, copy a profile, load a home patch, start a replacement DSH GUI, or inject into the user's running process. The canary runner (distinct from the host compatibility gate) checks installed DSH manifests against the exact versions `0.2.0-rc.2`, `0.2.1-alpha.1`, `0.2.1-rc.5`, `0.2.2-rc.5`, `0.2.3-alpha.4`, `0.3.0-rc.1`, `0.3.0-rc.5`, `0.4.0-rc.1`, and every DSH component must match the selected runtime; entry SHA-256 hashes are written to the receipt. Cordis and timer packages retain their independently versioned versions.

Actual services include the LLM registry, Agent registry/factory/loop, default-model selection, Session store, JSONL persistence, query/projection services, workspace registry, JSON/domain storage, local FS/attachments, Typert registry, commands, client connection/file uploads, system-prompt service, empty native ToolRuntime and SessionController. The graph mounts the official remote-access service (required by rc.5 SessionController, without a web server) and working-directory service with its fallback rooted in the synthetic workspace. The optional preset registry is absent: the companion reports an empty preset catalog, not a fabricated preset. No tools are advertised or executable.

File uploads require the real client connection service, whose BrowserAuth initializes a signing record. Only a **new, ephemeral in-memory** official `CredentialProvider` extension is supplied. It permits the one `client-connection/browser-session` record and rejects credential-reference resolution and other writes. The local credential provider, `.credentials.yaml`, `.env`, account/subscription providers and inherited model credentials are never loaded. The synthetic signing value is not persisted or printed.

## Checked scenarios

1. Real `create`, adopting the same explicit session identity; no LLM call during creation.
2. Queue prompt with an actual UUID requestId; durable original requestId preserved; repeating the same requestId causes no second call.
3. Real live `follow`: both provisional assistant chunks and durable final events.
4. Observer disconnect while a controlled model turn is running; disconnect does not cancel it.
5. Reconnect receives an authoritative replacement snapshot containing the completed turn and original requestId.
6. Explicit real controller cancellation reaches the custom adapter's AbortSignal and settles to idle.
7. Actual JSONL durability barrier, disposal, then a new Context over the isolated persisted state.
8. Cold `list`, `events` (`page` before 0.2.2), `projections` and one opening `follow` snapshot leave both Session and Agent unattached, with zero LLM calls.
9. Built companion adapter: absent-preset/session catalogs, cold-safe snapshot/watch, create/adopt, prompt, normalized provisional text, disconnect/reconnect and conservative observed-cursor cancellation.
10. Real in-process fork, spawn and nested fork through rc.5 `subagents.startActivation`: durable descriptor/provider/parent links, idle main Agent with one/two running descendants, watch transition back to zero, hidden child addresses/catalog entries, exact completed child results and released child Agents. `delivery: 'caller'` returns results without waking the idle parent; activation disposal owns cleanup.
11. Chat statistics from the real `dsh-session-stats` and `dsh-token-meter` projections, the model catalog from its real owner, and a chosen model with an effort for a new and for an existing chat. The choice is durable in the real session log, the next real request arrives with that model and effort, another chat keeps the default, and nothing writes the DSH default. As a control, `SessionController.selectModel` does trigger the same watcher. Registry mode repeats a create with a model over HTTP through the mounted plugin.
12. On 0.4.0 in registry mode: the `environment/change` record of a real first turn, two workspaces that share one folder, and a session that follows its workspace account after a move.

The full run records **31 checks** across controller (7), subagents (6), cold reads (4) and mobile adapter (14) since 1.1.0, with no phase skips (1.0.0 recorded 25, without the last six adapter checks for statistics, model catalog and model choice): 6 deterministic calls before remount (3 controller + 3 children) and 5 after remount (2 prompts + 3 for model choice). The original repair at `32eb825` recorded 24 checks before the prompt-outcomes check was added. `--controller-only` and `--registry-check` remain separate diagnostic modes, not substitutes for this full release gate. Unit tests additionally inject observer failures with one active child and with nested active children, and require no remaining Agents, model streams or subagent service before reusing the Context.

The cold-read boundary is essential: rc.2 `follow` promotes a prepared persisted session **after the opening snapshot is yielded**. Cold reads call `next()` once, then abort/`return()`, never a second pull. The companion watcher polls cold-safe authoritative openings rather than accidentally resuming a session.

Cancellation is session-active stop at admission. The companion's expected-cursor guard is conservative, not an atomic upstream run-ID cancellation primitive.

### Exact synthetic text

| Scenario | Prompt | Successful result |
| --- | --- | --- |
| Live | `DSH_MOBILE_CANARY_LIVE: synthetic prompt; return CANARY_OK.` | `CANARY_OK — deterministic official LLM adapter; no external model.` |
| Disconnected observation | `DSH_MOBILE_CANARY_RECONNECT: synthetic prompt; complete while observer is disconnected.` | `CANARY_RECONNECTED — completed while observation was disconnected.` |
| Cancellation | `DSH_MOBILE_CANARY_CANCEL: synthetic prompt; wait until explicitly cancelled.` | Partial `CANARY_CANCEL_PARTIA`, aborted/idle |
| Companion | `DSH_MOBILE_CANARY_MOBILE: synthetic prompt through the real companion adapter.` | `CANARY_MOBILE_OK — normalized from the real DSH SessionController.` |
| Companion cancellation | `DSH_MOBILE_CANARY_MOBILE_CANCEL: synthetic companion cancellation test.` | Partial `CANARY_MOBILE_CANCEL`, aborted/idle |

## Isolation and cleanup

- `DSH_HOME`, HOME/USERPROFILE and TEMP/TMP are replaced before official service imports/composition; only a small Windows boot environment is retained.
- A process-local guard blocks fetch, HTTP(S), sockets, TLS, HTTP2, UDP, DNS and subprocess launch. Ordinary mode cannot listen. Registry-check alone permits HTTP and sockets to **127.0.0.1 at its exact declared port, only while its own listener is active**. Live ports 3080/3081/19445 are always forbidden, as are other loopback ports, hostnames, external destinations, HTTPS and relay connections. FS write/open/mutation wrappers reject targets outside the owned run.
- The only model provider is `dsh-mobile-canary`, model `deterministic-text-v1`. Each request asserts this route and zero tools. Prompt selection uses the latest `role: 'user'` message with `source.kind === 'user'` and then requires exact admitted synthetic text; later model-visible runtime-context messages cannot replace that prompt. The stream emits valid block/text/usage/terminal chunks and nothing after finish; controlled gates make cancellation/disconnection deterministic.
- Assertions reject settings/configuration/live profile loader, account/telemetry, web server and process/tool services in the new Context. The optional registry-check phase permits only the audited Loader/Include graph above, rooted in its owned synthetic profile.
- Cleanup cancels/releases controlled work, disposes the entire Cordis graph, leaves the Windows-pinned current workspace before removing it, and deletes synthetic home/workspace/temp. There are no canary-owned services or firewall changes.
- No tracked file contains installation-specific absolute home paths, credentials or private conversation text. Receipts stay in the authorized cache.

These guards are **defense in depth, not an OS security sandbox**: native modules and already-captured APIs can bypass JavaScript wrappers. The explicit audited service allowlist, isolated paths and absent external adapters/tools are the governing safety boundary. This task does not assert cryptographic proof that the installation cannot be malicious. Forced process termination cannot guarantee effect cleanup; inspect its isolated run after an interruption. The bounded acceptance timeout rejects the test and attempts lifecycle cleanup; it is not a license to mutate the user's DSH installation.

## Optional bounded loopback host

Only after the full canary passes, the same process may expose the real companion host for a debug emulator flow:

```powershell
node tools/dsh-canary/run.mjs --serve --port 19443 --serve-ms 600000
```

The delegating operator should own/manage a long-lived background job. The canary does not spawn one. `--serve` requires an explicit unreserved port (live DSH/companion ports 3080/3081/19445 are rejected), binds **127.0.0.1 only**, and has a maximum lifetime of 30 minutes. It never permits an outbound connection. Node internally calls `dns.lookup` even for a numeric listen address; the guard resolves exactly `127.0.0.1` in memory, with no OS resolver. No production network/TLS acceptance is implied by debug HTTP.

A one-use pairing offer with read/execute grants for only `canary` is written to the private cache invitation as `{version:1,baseUrl,pairingToken}` (no pin for loopback HTTP). The token is never printed. The stderr `CANARY_READY` record contains only baseUrl, invitation/ready paths and lifetime. By default the invitation lives in the owned `run-*` child. Optional `--invitation-file '<installation>/cache/dsh-mobile/canary/<unique-name>.json'` is permitted only within that cache, with an existing nonredirected parent and exclusive creation; existing files are not overwritten or removed on failed creation.

The nonsensitive ready metadata includes `mode: isolated-dsh-canary`, workspace/host names, existingSessionId/existingMessage, createdSessionTitle, exact prompt/expectedAssistantText, expiresAt and closesAt. It may be consumed by a debug Android acceptance runner; do not display or copy the invitation token into logs or tracked test configuration.

The serve carrier also offers the model catalog, model choice and chat statistics of the real services, so the app can be checked end to end. Other phone features stay off in it.

Exactly three synthetic strings are admitted by the serve carrier before reaching DSH: the two cancellation prompts above and:

```text
DSH_MOBILE_CANARY_ANDROID: synthetic emulator prompt.
```

The Android response is:

```text
CANARY_SERVE_OK — deterministic real DSH; no external model.
```

Unknown/private prompts are rejected, not persisted. The server's receipt records only these synthetic serve requestIds/sessionIds, prompt text and outcomes; prelude calls are counted separately. A successful serve close removes its invitation/ready files, closes the host/adapter and disposes/removes the DSH state. Physical phone operation, real TLS/pins and production profile mounting remain separate gates.

## Receipt and verification

The final stdout is a compact JSON summary with checks/counters/cleanup and `receiptPath`. The full cache receipt contains:

- `kind`, exact installed DSH version, Node version, timestamps and `success`;
- per-phase checks plus actual normalized controller/companion message results;
- installed package versions and loaded entry hashes;
- controller/remounted adapter call counts;
- prohibited `networkAttempts`, `subprocessAttempts`, `outsideWrites`, total `listeners`, and remaining `activeListeners` (zero after cleanup);
- lifecycle/state cleanup results, or the failing phase/error/stack;
- optional serve-only synthetic request results.

Related companion regression verification (from the repository root; substitute the installation path, no live activation):

```powershell
$env:DSH_MOBILE_CORDIS_MODULE = Join-Path '<installation>/runtime' 'node_modules/@deepseek-ai/cordis/lib/index.js'
Push-Location host
npm.cmd run check
npx.cmd tsc --noEmit -p tsconfig.json
Pop-Location
```

With the variable set, `npm run check` also runs seven tests against real packages of that installation: plugin composition and disposal, the workspace registry, the transfer of uploads from plugin 0.7.0, the private relay configuration, and questions asked without a timeout, including the answer from the phone. They passed for 1.1.0 on the five versions of the table above. The phone canary does not replace them.

Record current test/check counts, package versions and actual canary counters in your ignored local receipt. Require zero prohibited network/subprocess/outside-write attempts, listener disposal and owned-state removal. The direct adapter canary supplies `expectedWorkspaceId` to create/prompt/cancel; the serve wrapper forwards it unchanged.

An isolated synthetic-model compatibility result is not production readiness or combined native UI/real-DSH end-to-end acceptance unless that distinct flow is separately executed and checked.
