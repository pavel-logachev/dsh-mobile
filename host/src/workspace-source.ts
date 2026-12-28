import { realpath, stat } from 'node:fs/promises';
import { basename, isAbsolute, parse } from 'node:path';
import { validOpaqueId } from './config.ts';
import { HostError } from './errors.ts';
import type { HostConfiguration, WorkspaceConfig } from './types.ts';

/** Read-only structural seams verified against installed dsh-workspace rc.2 through 0.4.0-rc.1. */
export interface DshWorkspace {
  readonly id: string;
  readonly title: string;
  /** Through 0.3.x the record owns exactly one directory and reports its state. */
  readonly path?: string;
  status?(): Promise<'ok' | 'missing-dir'>;
  /** Since 0.4.0 the record names an environment; its directories live in registry.environments. */
  readonly defaultEnvironmentId?: string;
  readonly sessionIds?: readonly string[];
}
export interface DshEnvironments {
  mainDirectory(id: string): string;
  unavailable(resources: readonly { kind: 'dir'; path: string }[]): Promise<readonly unknown[]>;
}
export interface DshWorkspaceRegistry {
  list(): readonly DshWorkspace[];
  readonly archivedSessionIds: readonly string[];
  /** Present together since 0.4.0, where a session belongs to the workspace that accounts its id. */
  readonly environments?: DshEnvironments;
  resolveBySession?(sessionId: string): DshWorkspace | undefined;
}
export interface WorkspaceSource {
  /** Registry identities are also valid upstream creation/attachment targets. */
  readonly kind: 'explicit' | 'dsh-registry';
  /** Fresh owner-selected scope, in display order. No client-supplied paths. */
  list(): Promise<readonly WorkspaceConfig[]>;
  /** Optional synchronous final revision check for a previously returned view.
   * The live registry implements this so no filesystem await can leave an old
   * workspace binding authoritative at upstream mutation admission.
   */
  isCurrent?(view: readonly WorkspaceConfig[], sessionId?: string): boolean;
  /** Workspace that accounts this session, or undefined when the folder decides. Remembered with the
   * view, so isCurrent(view, sessionId) also rejects a session moved to another workspace meanwhile. */
  sessionOwner?(view: readonly WorkspaceConfig[], sessionId: string): string | undefined;
  /** The same answer for a whole catalog from one synchronous pass over the accounts. */
  sessionOwners?(): (sessionId: string) => string | undefined;
  /** Empty for legacy explicit mode; registry mode uses the live global archive. */
  archivedSessionIds(): ReadonlySet<string>;
}
/** DSH rc.2 identity is exact fs.realpath output, including Windows case.
 * Canonicalizing spelling again or case-folding could merge distinct directories
 * on a case-sensitive volume. Explicit roots use this same safe identity.
 */
export function workspacePathKey(canonicalPath: string): string { return canonicalPath; }
function title(value: string, path: string): string {
  const clean = (text: string) => text.replace(/[\x00-\x1f\x7f-\x9f]/g, '').trim();
  const name = clean(value) || clean(basename(path) || parse(path).root) || 'Workspace';
  let result = '', bytes = 0;
  for (const char of name) { const size = Buffer.byteLength(char); if (bytes + size > 128) break; result += char; bytes += size; }
  return result.trim();
}
async function directory(path: string): Promise<boolean> { try { return (await stat(path)).isDirectory(); } catch { return false; } }
/** Inspected Cordis 4.0.4 ctx.get() returns a NEW tracing proxy per lookup.
 * Its original symbol identifies the provider's actual service; keep calling
 * through the proxy so Cordis context tracing/realm ownership stays intact.
 * Plain structural services use their own reference (including test fixtures).
 */
function registryIdentity(service: DshWorkspaceRegistry): unknown {
  return Reflect.get(service, Symbol.for('cordis.original')) ?? service;
}

/** The directory new sessions of a workspace start in, for either inspected record shape. */
function mainDirectory(service: DshWorkspaceRegistry, row: DshWorkspace): unknown {
  return service.environments ? service.environments.mainDirectory(row.defaultEnvironmentId!) : row.path;
}
async function available(service: DshWorkspaceRegistry, row: DshWorkspace, path: string): Promise<boolean> {
  return service.environments ? (await service.environments.unavailable([{ kind: 'dir', path }])).length === 0 : await row.status!() === 'ok';
}

/** Explicit roots are canonicalized once; registry identities/titles/order are never cached. */
export async function createWorkspaceSource(config: Pick<HostConfiguration, 'workspaceSource' | 'workspaces'>, registry?: () => DshWorkspaceRegistry | undefined): Promise<WorkspaceSource> {
  if (config.workspaceSource === 'dsh-registry') {
    if (config.workspaces?.length) throw new HostError('invalid_config');
    const current = (): DshWorkspaceRegistry => {
      try {
        const service = registry?.();
        if (!service || typeof service.list !== 'function' || !Array.isArray(service.archivedSessionIds) || !!service.environments !== (typeof service.resolveBySession === 'function')) throw new Error();
        return service;
      } catch { throw new HostError('workspace_registry_unavailable'); }
    };
    type Revision = { identity: unknown; entries: readonly { id: string; path: string; title: string }[] };
    const revisions = new WeakMap<readonly WorkspaceConfig[], Revision>();
    const unchanged = ({ identity, entries }: Revision): boolean => {
      const service = current(); // Still require the currently ACTIVE service on every check.
      if (registryIdentity(service) !== identity) return false;
      const rows = service.list();
      return Array.isArray(rows) && Math.min(rows.length, 100) === entries.length && entries.every((entry, index) => {
        const row = rows[index];
        return !!row && row.id === entry.id && mainDirectory(service, row) === entry.path && row.title === entry.title;
      });
    };
    const owners = new WeakMap<readonly WorkspaceConfig[], Map<string, string | undefined>>();
    const ownerOf = (service: DshWorkspaceRegistry, sessionId: string) => service.environments ? service.resolveBySession!(sessionId)?.id : undefined;
    current(); // Fail closed at startup, rather than serving an accidental empty/all-folders scope.
    return {
      kind: 'dsh-registry',
      async list() {
        try {
          const service = current();
          const rows = service.list(); // Synchronous durable sidebar order, on EVERY request/check.
          if (!Array.isArray(rows)) throw new Error();
          const ids = new Set<string>(), paths = new Set<string>();
          const entries = rows.slice(0, 100).map(row => {
            if (!row || !validOpaqueId(row.id) || typeof row.title !== 'string' || ids.has(row.id) || (service.environments ? typeof row.defaultEnvironmentId !== 'string' : typeof row.status !== 'function')) throw new Error();
            const path = mainDirectory(service, row);
            // Only 0.4.0 allows several workspaces to start in one directory.
            if (typeof path !== 'string' || !isAbsolute(path) || (!service.environments && paths.has(workspacePathKey(path)))) throw new Error();
            ids.add(row.id); paths.add(workspacePathKey(path));
            return { row, id: row.id, path, title: row.title, workspace: { id: row.id, name: title(row.title, path), path } };
          });
          const present = await Promise.all(entries.map(async ({ row, path, workspace }) => await available(service, row, path) ? workspace : undefined));
          // The availability check yields to filesystem I/O. A service replacement/removal or
          // revision of the bounded visible registry must never authorize the
          // old projection. rc.2 has no revision counter: compare exact identity,
          // canonical paths, titles and order synchronously after every await.
          const revision = { identity: registryIdentity(service), entries };
          if (!unchanged(revision)) throw new Error();
          const visible = present.filter((item): item is WorkspaceConfig => item !== undefined);
          revisions.set(visible, revision);
          return visible;
        } catch { throw new HostError('workspace_registry_unavailable'); }
      },
      isCurrent(view, sessionId) {
        try {
          const revision = revisions.get(view), bound = owners.get(view);
          return !!revision && unchanged(revision) && (sessionId === undefined || !bound?.has(sessionId) || bound.get(sessionId) === ownerOf(current(), sessionId));
        } catch { throw new HostError('workspace_registry_unavailable'); }
      },
      sessionOwner(view, sessionId) {
        try {
          const owner = ownerOf(current(), sessionId), bound = owners.get(view) ?? new Map<string, string | undefined>();
          bound.set(sessionId, owner); owners.set(view, bound);
          return owner;
        } catch { throw new HostError('workspace_registry_unavailable'); }
      },
      sessionOwners() {
        try {
          const service = current();
          if (!service.environments) return () => undefined;
          const accounts = new Map<string, string>();
          for (const row of service.list()) for (const id of row.sessionIds ?? []) accounts.set(id, row.id);
          // sessionIds omits a session whose header is not indexed yet; ask the account itself.
          return sessionId => accounts.get(sessionId) ?? service.resolveBySession!(sessionId)?.id;
        } catch { throw new HostError('workspace_registry_unavailable'); }
      },
      archivedSessionIds() {
        try { return new Set(current().archivedSessionIds); }
        catch { throw new HostError('workspace_registry_unavailable'); }
      },
    };
  }
  if (config.workspaceSource !== undefined && config.workspaceSource !== 'explicit') throw new HostError('invalid_config');
  if (!Array.isArray(config.workspaces) || !config.workspaces.length || config.workspaces.length > 100) throw new HostError('invalid_config');
  const workspaces: WorkspaceConfig[] = [], ids = new Set<string>(), paths = new Set<string>();
  try {
    for (const entry of config.workspaces) {
      if (!entry || !validOpaqueId(entry.id) || typeof entry.name !== 'string' || !entry.name.trim() || !isAbsolute(entry.path)) throw new Error();
      const path = await realpath(entry.path), key = workspacePathKey(path);
      if (!await directory(path) || ids.has(entry.id) || paths.has(key)) throw new Error();
      ids.add(entry.id); paths.add(key); workspaces.push({ ...entry, path });
    }
  } catch { throw new HostError('invalid_config'); }
  return { kind: 'explicit', async list() { return workspaces; }, archivedSessionIds() { return new Set(); } };
}
