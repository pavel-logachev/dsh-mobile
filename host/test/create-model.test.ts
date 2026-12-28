import assert from 'node:assert/strict';
import { test } from 'node:test';
import { mkdtemp, mkdir, realpath, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { randomUUID } from 'node:crypto';
import { createDshAdapter, modelCheck } from '../src/dsh-adapter.ts';
import { HostError } from '../src/errors.ts';
import type { DshModelCatalog, DshModelController, DshModelRegistry, DshSessionController } from '../src/dsh-adapter.ts';

const catalog: DshModelCatalog = {
  default: { provider: 'deepseek', model: 'v4', reasoningEffort: 'high' },
  groups: [{ id: 'deepseek', models: [{ id: 'v4', name: 'Synthetic V4', reasoning: { efforts: [{ id: 'low', name: 'Low' }, { id: 'high', name: 'High' }], defaultEffort: 'high' } }] }],
};
function controller(overrides: Partial<DshSessionController> = {}): DshSessionController {
  return { async list() { return { items: [] }; }, follow() { throw new Error('unused'); }, async page() { return {}; }, async projections() { return {}; },
    async create() { return { sessionId: 'chat' }; }, async prompt() { return {}; }, cancel() { return {}; }, ...overrides };
}
const registry: DshModelRegistry = { async isModelInCatalog() { return true; }, async resolveCallConfig(config) { return config; } };
async function setup(t: any, options: { controller?: DshSessionController; modelCatalog?: DshModelController['catalog']; version?: string; llm?: DshModelRegistry } = {}) {
  const dir = await realpath(await mkdtemp(join(tmpdir(), 'mobile-model-create-'))); await mkdir(join(dir, 'w'));
  const adapter = await createDshAdapter({ dshVersion: options.version ?? '0.4.0-rc.1', workspaces: [{ id: 'w', name: 'W', path: join(dir, 'w') }],
    sessionController: options.controller ?? controller(), ...(options.modelCatalog ? { modelController: () => ({ catalog: options.modelCatalog! }) } : {}), modelInfo: async () => ({ inputModalities: ['text', 'image'] }), checkModel: modelCheck(options.llm ?? registry) });
  t.after(async () => { adapter.dispose(); await rm(dir, { recursive: true, force: true }); });
  return { adapter, signal: new AbortController().signal };
}

test('modelController catalog supplies models, defaultEffort and create capability', async t => {
  let reads = 0;
  const { adapter, signal } = await setup(t, { controller: controller({ async selectModel() { return {}; } }), modelCatalog: async () => { reads++; return structuredClone(catalog); } });
  assert.equal(adapter.phoneCapabilities().models, true, 'modelController works without sessionController.modelCatalog');
  assert.equal(adapter.phoneCapabilities().createModelSelection, true);
  const result = await adapter.models(signal);
  assert.deepEqual(result.default, catalog.default);
  assert.deepEqual(result.items, [{ provider: 'deepseek', id: 'v4', name: 'Synthetic V4', supportsImages: true,
    reasoningEfforts: [{ id: 'low', name: 'Low' }, { id: 'high', name: 'High' }], defaultEffort: 'high' }]);
  assert.ok(reads >= 1);
});

const choice = { provider: 'deepseek', model: 'v4', reasoningEffort: 'high' };
/** A live DSH Agent as resolveAgent returns it, with its session-scoped model choice. */
function live(calls: unknown[], overrides: Partial<DshSessionController> = {}): DshSessionController {
  return controller({
    async list() { return { items: [{ sessionId: 'chat', agentAvailable: true, meta: {} }] } as any; },
    async create() { calls.push(['create']); return { sessionId: 'chat' }; },
    async resolveAgent(sessionId) { calls.push(['resolve', sessionId]); return { agent: { model: { select(selection: unknown) { calls.push(['select', selection]); } } } }; },
    async selectModel(request) { calls.push(['selectModel', request]); return {}; },
    ...overrides,
  });
}
const modelCatalog = async () => structuredClone(catalog);
const create = (model: unknown) => ({ workspaceId: 'w', requestId: randomUUID(), model: model as typeof choice });

test('a new-chat model is checked before create and recorded only in the chat', async t => {
  const calls: unknown[] = [];
  const { adapter, signal } = await setup(t, { controller: live(calls), modelCatalog });
  assert.equal(adapter.phoneCapabilities().sessionModelSelection, true);
  assert.equal((await adapter.createSession(create(choice), signal, 'w')).sessionId, 'chat');
  assert.deepEqual(calls, [['create'], ['resolve', 'chat'], ['select', choice]], 'selectModel would also change the DSH default');
  calls.length = 0;
  await assert.rejects(adapter.createSession(create({ provider: 'deepseek', model: 'missing' }), signal, 'w'), { code: 'invalid_request' });
  await assert.rejects(adapter.createSession(create({ ...choice, reasoningEffort: 'max' }), signal, 'w'), { code: 'invalid_request' });
  assert.deepEqual(calls, [], 'invalid model/effort never creates a Session');
});

test('the LLM registry refuses an unavailable model or effort before anything changes', async t => {
  for (const llm of [
    { async isModelInCatalog() { return false; }, async resolveCallConfig(config) { return config; } },
    { async resolveCallConfig() { throw new Error('no such effort'); } },
  ] satisfies DshModelRegistry[]) {
    const calls: unknown[] = [];
    const { adapter, signal } = await setup(t, { controller: live(calls), modelCatalog, llm });
    await assert.rejects(adapter.createSession(create(choice), signal, 'w'), { code: 'invalid_request' });
    assert.deepEqual(calls, []);
  }
});

test('DSH up to 0.2.1 has only selectModel and does not promise to keep the default', async t => {
  for (const version of ['0.2.0-rc.2', '0.2.1-alpha.1', '0.2.1-rc.5']) {
    const calls: unknown[] = [];
    const { adapter, signal } = await setup(t, { controller: live(calls), modelCatalog, version });
    assert.equal(adapter.phoneCapabilities().createModelSelection, true);
    assert.equal(adapter.phoneCapabilities().sessionModelSelection, false);
    await adapter.createSession(create(choice), signal, 'w');
    assert.deepEqual(calls, [['create'], ['selectModel', { sessionId: 'chat', ...choice }]]);
  }
});

test('a failed choice after create is indeterminate and never falls back to the DSH default', async t => {
  for (const resolveAgent of [
    async () => ({ error: new HostError('invalid_request') }),
    async () => ({ agent: {} }),
    async () => ({ agent: { model: { select() { throw new HostError('invalid_request'); } } } }),
  ] satisfies DshSessionController['resolveAgent'][]) {
    const calls: unknown[] = [];
    const { adapter, signal } = await setup(t, { controller: live(calls, { resolveAgent }), modelCatalog });
    await assert.rejects(adapter.createSession(create(choice), signal, 'w'), (error: any) => error?.code === 'unavailable');
    assert.deepEqual(calls, [['create']]);
  }
});
