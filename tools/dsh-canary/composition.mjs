import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { createDeterministicAdapter, ephemeralBrowserCredentials, PROVIDER, MODEL } from './deterministic.mts';

const VERIFIED_VERSIONS = ['0.2.0-rc.2', '0.2.1-alpha.1', '0.2.1-rc.5', '0.2.2-rc.5', '0.2.3-alpha.4', '0.3.0-rc.1', '0.3.0-rc.5', '0.4.0-rc.1'];
function componentsFor(version) {
  const isV022 = version.startsWith('0.2.2-');
  const isV040OrNewer = version.startsWith('0.4.');
  const isV030OrNewer = version.startsWith('0.3.') || isV040OrNewer;
  const isV023OrNewer = version.startsWith('0.2.3-') || isV030OrNewer;
  return [
    ['cordis-plugin-timer', {}], ['dsh-typert-registry', {}],
    ['dsh-api-remote-access', {}],
    ...(isV022 || isV023OrNewer ? [['dsh-api-gateway', {}]] : []),
    ['dsh-llm', {}], [isV023OrNewer ? 'dsh-session-store' : 'dsh-session', {}],
    ...(isV023OrNewer ? [['dsh-session-data-persisted', {}]] : []),
    ['dsh-session-projection', {}],
    ['dsh-session-query', {}], ['dsh-agent', {}], ['dsh-commands', {}],
    ['dsh-client-connection', {}], ['dsh-client-file-upload', {}],
    ['dsh-system-prompt', { includeHarnessIdentity: false, includeRuntimeContext: false, personaPrefix: 'Isolated synthetic DSH Mobile canary.' }],
    ['dsh-tools', isV022 || isV023OrNewer ? {} : { mode: 'native' }],
    ...(isV022 ? [['dsh-tool-executor-native', {}]] : isV023OrNewer ? [['dsh-tool-registry-native', {}]] : []),
    ['dsh-agent-loop', isV030OrNewer ? { maxParallelToolCalls: 1 } : { agents: [], maxParallelToolCalls: 1 }],
    ['dsh-agent-default-model', { provider: PROVIDER, model: MODEL }],
    // Official read models behind the phone statistics screen.
    ...(isV022 || isV023OrNewer ? [['dsh-session-stats', {}], ['dsh-token-meter', {}]] : []),
    // The model catalog left SessionController in 0.2.3. Mount its real owner without the
    // sibling settings/credentials controllers, which stay forbidden in this graph.
    ...(isV023OrNewer ? [['dsh-api-settings-controller', undefined, 'ModelController']] : []),
    // Part of dsh-base 0.4.0: writes environment/change into every accounted session.
    ...(isV040OrNewer ? [['dsh-sandbox-policy', { mode: 'read-only' }], ['dsh-session-environment', {}]] : []),
    ['dsh-storage', {}], ['dsh-storage-domain', { backend: 'json' }],
    ['dsh-workspace', {}], ['dsh-api-session-controller', isV023OrNewer ? {} : { nativeOpen: false }],
  ];
}

export function officialLoader(runtimeRoot) {
  const require = createRequire(path.join(runtimeRoot, 'node_modules', '@deepseek-ai', 'dsh', 'package.json'));
  const evidence = [];
  let installedVersion;
  const allowed = new Set(['cordis', 'cordis-plugin-loader', 'cordis-plugin-include', 'dsh-app-boot', 'dsh-agent-preset-registry', 'dsh-agent-preset', 'dsh-api-workspace-controller', 'dsh-api-gateway', 'dsh-credentials', 'dsh-subagent', 'dsh-subagent-fork-in-process', 'dsh-subagent-spawn-in-process', 'dsh-session', 'dsh-session-store', 'dsh-session-data-persisted', 'dsh-tool-executor-native', 'dsh-tool-registry-native', 'dsh-session-stats', 'dsh-token-meter', 'dsh-api-settings-controller', 'dsh-sandbox-policy', 'dsh-session-environment', ...componentsFor('0.2.1-rc.5').map(([id]) => id), 'dsh-working-directory', 'dsh-session-persistence-jsonl', 'dsh-storage-json', 'dsh-fs-local', 'dsh-attachment-local']);
  return {
    evidence,
    get installedVersion() { return installedVersion; },
    async load(id) {
      assert.ok(allowed.has(id), 'Official canary composition allowlist');
      const pkg = path.join(runtimeRoot, 'node_modules', '@deepseek-ai', id, 'package.json');
      const manifest = JSON.parse(await readFile(pkg, 'utf8'));
      if (id.startsWith('dsh-')) assert.equal(manifest.version, installedVersion, `Installed ${id} version must match the verified DSH runtime`);
      const entry = require.resolve(`@deepseek-ai/${id}`);
      evidence.push({ package: manifest.name, version: manifest.version, sha256: createHash('sha256').update(await readFile(entry)).digest('hex') });
      return import(pathToFileURL(entry).href);
    },
    async version() {
      const manifest = JSON.parse(await readFile(path.join(runtimeRoot, 'node_modules', '@deepseek-ai', 'dsh', 'package.json'), 'utf8'));
      assert.ok(VERIFIED_VERSIONS.includes(manifest.version), `Verified DSH versions only: ${VERIFIED_VERSIONS.join(', ')}`);
      installedVersion = manifest.version;
      return installedVersion;
    },
  };
}

/** Real official registries, factory/loop, query, projection, persistence and controller. */
export async function composeRuntime(loader, directories, { compression = 'none' } = {}) {
  const { Context } = await loader.load('cordis');
  const { CredentialProvider } = await loader.load('dsh-credentials');
  const { LlmAdapter } = await loader.load('dsh-llm');
  const deterministic = createDeterministicAdapter(LlmAdapter);
  const ctx = new Context();
  const fibers = [];
  const mounted = [];
  try {
    ctx.plugin(ephemeralBrowserCredentials(CredentialProvider));
    for (const [id, config, exported] of [
      ...componentsFor(loader.installedVersion),
      ['dsh-session-persistence-jsonl', { root: directories.sessions, compression }],
      ['dsh-storage-json', { root: directories.storages }],
      ['dsh-fs-local', { cwd: directories.workspace }],
      ['dsh-working-directory', { defaultDirectory: directories.workspace }],
      ['dsh-attachment-local', { dshHome: directories.home }],
    ]) {
      const module = await loader.load(id);
      if (exported) assert.equal(typeof module[exported], 'function', `Installed ${id} exports ${exported}`);
      const fiber = ctx.plugin(exported ? module[exported] : module.default ?? module, config);
      fibers.push(fiber);
      mounted.push(exported ? `${id}/${exported}` : id);
    }
    const register = ctx.inject(['llm'], llmCtx => { llmCtx.llm.registerAdapter([PROVIDER], deterministic); });
    fibers.push(register);
    await Promise.all(fibers.map(fiber => fiber.await()));
    await Promise.all(fibers.map(fiber => fiber.await()));
    for (const fiber of fibers) assert.equal(fiber.state, 2, `Inactive component ${fiber.name}`);
    for (const service of ['sessionController', 'remoteAccess', 'workingDirectory', 'agentLoop', 'sessionPersistence', 'workspaceRegistry', 'attachments', 'fileUploads']) assert.ok(ctx.get(service), `Required real service ${service}`);
    for (const service of ['settings', 'configEditor', 'profileContext', 'loader', 'webServer', 'subprocess', 'mcp', 'authorization', 'deepseekAccount', 'otel', 'productTelemetry']) {
      assert.equal(ctx.get(service), undefined, `Forbidden service ${service}`);
    }
    assert.deepEqual(ctx.llm.listProviders().map(provider => provider.id), [PROVIDER]);
    assert.deepEqual(ctx.llm.listConfigurableProviders(), []);
    assert.deepEqual(typeof ctx.tools.schemas === 'function' ? ctx.tools.schemas() : ctx.tools.getAll(), []);
    ctx.tools.guard(() => 'Tool execution is prohibited in the real DSH canary');
    const workspace = await ctx.workspaceRegistry.create(directories.workspace, 'Synthetic canary workspace');
    return { ctx, deterministic, mounted, workspace, version: loader.installedVersion, async dispose() {
      for (const agent of ctx.agents.list()) agent.cancel({ kind: 'disposed' });
      deterministic.releaseAll();
      await ctx.fiber.dispose();
      assert.equal(deterministic.active, 0, 'No model streams after disposal');
    } };
  } catch (error) {
    deterministic.releaseAll();
    await ctx.fiber.dispose();
    throw error;
  }
}
