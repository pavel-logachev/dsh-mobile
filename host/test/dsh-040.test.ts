import assert from 'node:assert/strict';
import { mkdtemp, mkdir, realpath, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { randomUUID } from 'node:crypto';
import { test } from 'node:test';
import { createDshAdapter } from '../src/dsh-adapter.ts';
import { createWorkspaceSource } from '../src/workspace-source.ts';
import type { DshWorkspace } from '../src/workspace-source.ts';
import { historyCases, historyPage, historyRecords } from './fixtures/history-surface.ts';
import { opening, requestId, summary } from './fixtures/rc2.ts';

const config = { workspaceSource: 'dsh-registry' as const };
const signal = () => new AbortController().signal;

/** Registry shape inspected in dsh-workspace 0.4.0-rc.1: no `path`/`status()` on a row, the folder lives
 * in `environments`, and a session belongs to the workspace that accounts its id. */
async function registry040(t: any) {
  const root = await realpath(await mkdtemp(join(tmpdir(), 'dsh-mobile-040-')));
  t.after(() => rm(root, { recursive: true, force: true }));
  for (const name of ['shared', 'other', 'elsewhere']) await mkdir(join(root, name));
  const folders = new Map<string, string>([['env-first', join(root, 'shared')], ['env-second', join(root, 'shared')], ['env-other', join(root, 'other')]]);
  const accounts = new Map<string, string>(), missing = new Set<string>();
  let rows: DshWorkspace[] = [['first', 'First'], ['second', 'Second'], ['other', 'Other']].map(([id, title]) => ({
    id: id!, title: title!, defaultEnvironmentId: `env-${id}`,
    get sessionIds() { return [...accounts].filter(([, owner]) => owner === id).map(([session]) => session); },
  }));
  const service = {
    list: () => rows, archivedSessionIds: [] as string[],
    environments: {
      mainDirectory(id: string) { const path = folders.get(id); if (!path) throw new Error('Unknown environment'); return path; },
      async unavailable(resources: readonly { kind: 'dir'; path: string }[]) { return resources.filter(item => missing.has(item.path)); },
    },
    resolveBySession(id: string) { return rows.find(row => row.id === accounts.get(id)); },
  };
  return { root, folders, accounts, missing, service, setRows(next: DshWorkspace[]) { rows = next; }, rows: () => rows, source: await createWorkspaceSource(config, () => service) };
}

async function adapter040(t: any, overrides: Record<string, unknown> = {}) {
  const h = await registry040(t);
  const calls: unknown[] = [];
  let rows = [{ ...structuredClone(summary), cwd: join(h.root, 'shared'), running: true }];
  const frame: any = structuredClone(opening); frame.header.cwd = rows[0]!.cwd;
  const controller: any = {
    async list() { return { items: rows }; }, async *follow() { yield structuredClone(frame); }, async projections() { return frame.projections; },
    async create(input: any) { calls.push(['create', input]); return { sessionId: input.sessionId }; }, async prompt(input: any) { calls.push(['prompt', input]); }, cancel() { return {}; }, ...overrides,
  };
  const adapter = await createDshAdapter({ dshVersion: '0.4.0-rc.1', sessionController: controller, workspaceSource: h.source, pollIntervalMs: 60_000 });
  t.after(async () => { adapter.dispose(); });
  return { ...h, adapter, calls, frame, controller, setSessions(next: typeof rows) { rows = next; }, sessions: () => rows };
}

test('0.4.0 registry lists environment folders, allows a shared folder and hides an unavailable one', async t => {
  const h = await registry040(t);
  assert.deepEqual((await h.source.list()).map(item => [item.id, item.name, item.path]), [
    ['first', 'First', join(h.root, 'shared')], ['second', 'Second', join(h.root, 'shared')], ['other', 'Other', join(h.root, 'other')]]);
  h.missing.add(join(h.root, 'other'));
  assert.deepEqual((await h.source.list()).map(item => item.id), ['first', 'second']);
  const view = await h.source.list();
  assert.equal(h.source.isCurrent!(view), true);
  h.folders.set('env-second', join(h.root, 'other'));
  assert.equal(h.source.isCurrent!(view), false, 'a retargeted environment retires the old view');
  h.folders.delete('env-second');
  await assert.rejects(h.source.list(), { code: 'workspace_registry_unavailable' });
});

test('a registry matching neither inspected shape fails closed', async t => {
  const h = await registry040(t);
  const { resolveBySession: _resolve, ...withoutAccounts } = h.service, { environments: _environments, ...withoutEnvironments } = h.service;
  for (const service of [withoutAccounts, withoutEnvironments]) {
    await assert.rejects(createWorkspaceSource(config, () => service as any), { code: 'workspace_registry_unavailable' });
  }
  const pathless = await createWorkspaceSource(config, () => ({ list: h.service.list, archivedSessionIds: [] }));
  await assert.rejects(pathless.list(), { code: 'workspace_registry_unavailable' }, '0.4.0 rows without an environment service are not guessed');
});

test('0.4.0 sessions belong to the accounting workspace, not to the first one in the same folder', async t => {
  const h = await adapter040(t);
  const cwd = join(h.root, 'shared'), row = h.sessions()[0]!;
  h.setSessions([{ ...row, sessionId: 'in-second' }, { ...row, sessionId: 'moved-away', cwd: join(h.root, 'elsewhere') }, { ...row, sessionId: 'unaccounted' },
    { ...row, sessionId: 'unaccounted-outside', cwd: join(h.root, 'elsewhere') }, { ...row, sessionId: 'hidden-owner' }]);
  h.accounts.set('in-second', 'second'); h.accounts.set('moved-away', 'other'); h.accounts.set('hidden-owner', 'other-hidden');
  h.setRows([...h.rows(), { id: 'other-hidden', title: 'Folder is gone', defaultEnvironmentId: 'env-gone', sessionIds: ['hidden-owner'] }]);
  h.folders.set('env-gone', join(h.root, 'gone')); h.missing.add(join(h.root, 'gone'));
  const listed = await h.adapter.listSessions(signal());
  assert.deepEqual(Object.fromEntries(listed.map(item => [item.id, item.workspaceId])), { 'in-second': 'second', 'moved-away': 'other', unaccounted: 'first' },
    'the folder decides only for a session no workspace accounts, and a hidden owner is never replaced by a folder match');
  assert.equal(cwd, h.folders.get('env-first'));
});

test('a 0.4.0 session moved to another workspace is refused under the old authorization', async t => {
  const h = await adapter040(t);
  h.accounts.set('session-fixture', 'first');
  await h.adapter.prompt('session-fixture', 'Allowed', requestId, signal(), 'first');
  assert.equal(h.calls.length, 1);
  await assert.rejects(h.adapter.prompt('session-fixture', 'Wrong workspace', randomUUID(), signal(), 'second'), { code: 'not_found' });
  h.accounts.set('session-fixture', 'second');
  await assert.rejects(h.adapter.prompt('session-fixture', 'Moved', randomUUID(), signal(), 'first'), { code: 'not_found' });
  assert.equal((await h.adapter.snapshot('session-fixture', signal())).session.workspaceId, 'second');
  assert.equal(h.calls.length, 1, 'neither refused prompt reaches DSH');

  const view = await h.source.list();
  assert.equal(h.source.sessionOwner!(view, 'session-fixture'), 'second');
  assert.equal(h.source.isCurrent!(view, 'session-fixture'), true);
  h.accounts.set('session-fixture', 'other');
  assert.equal(h.source.isCurrent!(view, 'session-fixture'), false, 'a move after authorization is caught by the final synchronous check');
  assert.equal(h.source.isCurrent!(view, 'another-session'), true);
});

test('an environment/change record from the first 0.4.0 turn does not turn the chat unsupported', async t => {
  const h = await adapter040(t);
  h.accounts.set('session-fixture', 'first');
  h.frame.records.push({ type: 'event', event: { seq: 8, time: 1700000000008, type: 'environment/change', data: { id: 'PRIVATE-environment' } } });
  h.frame.cursor = 8; h.frame.projections.asOfSeq = 8;
  const snapshot = await h.adapter.snapshot('session-fixture', signal());
  assert.equal(snapshot.notice, undefined);
  assert.equal(snapshot.cursor, 8); assert.ok(snapshot.messages.length > 0);
  assert.equal(JSON.stringify(snapshot).includes('PRIVATE-environment'), false);
  h.frame.records.push({ type: 'event', event: { seq: 9, time: 1700000000009, type: 'environment/unknown-future', data: {} } });
  h.frame.cursor = 9; h.frame.projections.asOfSeq = 9;
  assert.match((await h.adapter.snapshot('session-fixture', signal())).notice ?? '', /unsupported event/, 'only the inspected event is allowed');
});

for (const surface of ['events', 'both', 'page', 'neither'] as const) test(`compacted history recovery reads through ${surface}`, async t => {
  const fixture = historyCases[1]!, records = historyRecords(fixture), cursor = records.at(-1)!.event.seq;
  const reads: string[] = [];
  const read = (name: string) => async (request: any) => { reads.push(name); return historyPage(records, request.throughSeq, request.beforeSeq, request.maxMessages); };
  const h = await adapter040(t, { ...(surface === 'events' || surface === 'both' ? { events: read('events') } : {}), ...(surface === 'page' || surface === 'both' ? { page: read('page') } : {}) });
  h.accounts.set('session-fixture', 'first');
  Object.assign(h.frame, { cursor, hasMore: fixture.firstSeq > 0, records: records.slice(fixture.firstSeq) }); h.frame.projections.asOfSeq = cursor;
  if (surface === 'neither') { const cut = await h.adapter.snapshot('session-fixture', signal()).catch(error => error); assert.ok(cut.code === 'unavailable' || cut.notice, 'no reader is an explicit gap, never a silently short chat'); return; }
  const snapshot = await h.adapter.snapshot('session-fixture', signal());
  assert.equal(snapshot.messages.length, 100); assert.equal(snapshot.notice, undefined);
  assert.deepEqual(new Set(reads), new Set([surface === 'page' ? 'page' : 'events']), 'events is preferred: 0.4.0 removed the page alias');
});
