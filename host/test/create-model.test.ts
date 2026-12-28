import assert from 'node:assert/strict';
import { test } from 'node:test';
import { mkdtemp, mkdir, realpath, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { randomUUID } from 'node:crypto';
import { createDshAdapter } from '../src/dsh-adapter.ts';
import { HostError } from '../src/errors.ts';
import type { DshModelCatalog, DshModelController, DshSessionController } from '../src/dsh-adapter.ts';

const catalog: DshModelCatalog = {
  default: { provider: 'deepseek', model: 'v4', reasoningEffort: 'high' },
  groups: [{ id: 'deepseek', models: [{ id: 'v4', name: 'Synthetic V4', reasoning: { efforts: [{ id: 'low', name: 'Low' }, { id: 'high', name: 'High' }], defaultEffort: 'high' } }] }],
};
function controller(overrides: Partial<DshSessionController> = {}): DshSessionController {
  return { async list() { return { items: [] }; }, follow() { throw new Error('unused'); }, async page() { return {}; }, async projections() { return {}; },
    async create() { return { sessionId: 'chat' }; }, async prompt() { return {}; }, cancel() { return {}; }, ...overrides };
}
async function setup(t: any, options: { controller?: DshSessionController; modelCatalog?: DshModelController['catalog'] } = {}) {
  const dir = await realpath(await mkdtemp(join(tmpdir(), 'mobile-model-create-'))); await mkdir(join(dir, 'w'));
  const adapter = await createDshAdapter({ dshVersion: '0.3.0-rc.1', workspaces: [{ id: 'w', name: 'W', path: join(dir, 'w') }],
    sessionController: options.controller ?? controller(), ...(options.modelCatalog ? { modelController: () => ({ catalog: options.modelCatalog! }) } : {}), modelInfo: async () => ({ inputModalities: ['text', 'image'] }) });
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

test('new-chat model selection validates before create and selects before returning', async t => {
  const calls: unknown[] = [];
  let created = 0;
  const controllerWithCalls = controller({
    async create(request) { created++; calls.push(['create', request.agentPreset]); return { sessionId: 'session-created' }; },
    async selectModel(request) { calls.push(['select', request]); return {}; },
  });
  const { adapter, signal } = await setup(t, { controller: controllerWithCalls, modelCatalog: async () => structuredClone(catalog) });
  const requestId = randomUUID();
  const createdResult = await adapter.createSession({ workspaceId: 'w', requestId, presetId: undefined,
    model: { provider: 'deepseek', model: 'v4', reasoningEffort: 'high' } }, signal, 'w');
  assert.equal(createdResult.sessionId, 'session-created');
  assert.equal(created, 1);
  assert.deepEqual(calls, [['create', undefined], ['select', { sessionId: 'session-created', provider: 'deepseek', model: 'v4', reasoningEffort: 'high' }]]);
  await assert.rejects(adapter.createSession({ workspaceId: 'w', requestId: randomUUID(), model: { provider: 'deepseek', model: 'missing' } }, signal, 'w'), { code: 'invalid_request' });
  await assert.rejects(adapter.createSession({ workspaceId: 'w', requestId: randomUUID(), model: { provider: 'deepseek', model: 'v4', reasoningEffort: 'max' } }, signal, 'w'), { code: 'invalid_request' });
  assert.equal(created, 1, 'invalid model/effort never creates a Session');
});

test('selectModel failure after create is indeterminate rather than a clean rejection', async t => {
  let created = 0;
  const controllerWithFailure = controller({
    async create() { created++; return { sessionId: 'session-created' }; },
    async selectModel() { throw new HostError('invalid_request'); },
  });
  const { adapter, signal } = await setup(t, { controller: controllerWithFailure, modelCatalog: async () => structuredClone(catalog) });
  await assert.rejects(adapter.createSession({ workspaceId: 'w', requestId: randomUUID(), model: { provider: 'deepseek', model: 'v4', reasoningEffort: 'high' } }, signal, 'w'),
    (error: any) => error?.code === 'unavailable');
  assert.equal(created, 1);
});
