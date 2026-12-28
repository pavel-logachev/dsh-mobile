import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';

/** Packages of the DSH installation that owns DSH_MOBILE_CORDIS_MODULE. */
export function installedDsh(cordisModule: string) {
  const require = createRequire(cordisModule);
  const load = (name: string): Promise<any> => import(pathToFileURL(require.resolve(name)).href);
  const has = (name: string) => { try { require.resolve(name); return true; } catch { return false; } };
  return {
    load,
    /**
     * Mount the real session and Agent registries in memory: no persistence, gateway or profile.
     * 0.2.2 made the Agent registry depend on session projections; 0.2.3 moved the session store
     * into its own package on top of session data.
     */
    async mountAgents(ctx: any) {
      const separateStore = has('@deepseek-ai/dsh-session-store');
      if (separateStore) await ctx.plugin((await load('@deepseek-ai/dsh-session-data-persisted')).default);
      const { SessionStore } = await load(separateStore ? '@deepseek-ai/dsh-session-store' : '@deepseek-ai/dsh-session');
      await ctx.plugin(SessionStore);
      await ctx.plugin((await load('@deepseek-ai/dsh-session-projection')).default);
      await ctx.plugin((await load('@deepseek-ai/dsh-agent')).AgentRegistry);
    },
    /** One live session owned by the mounted store. */
    async createSession(ctx: any, id: string) {
      const sessions = ctx.get('sessions'), data = ctx.get('sessionData');
      if (!data) return sessions.create(id);
      const session = sessions.prepare(await data.create(id, {}), { mode: 'create' });
      sessions.enter(session); sessions.announce(session);
      return session;
    },
  };
}
