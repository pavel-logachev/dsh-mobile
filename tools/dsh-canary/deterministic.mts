import assert from 'node:assert/strict';
import { EventEmitter } from 'node:events';
import type { LlmAdapter, GenerateOptions, StreamChunk, LlmResolvedModelInfo } from '@deepseek-ai/dsh-llm';
// Declares the 'agent-message' source kind this adapter admits; type-only, erased at runtime.
import type {} from '@deepseek-ai/dsh-subagent';
import type { CredentialProvider, CredentialKey, CredentialRecord } from '@deepseek-ai/dsh-credentials';

export const PROVIDER = 'dsh-mobile-canary';
export const MODEL = 'deterministic-text-v1';
/** A second model with reasoning efforts, so a choice can differ from the runtime default. */
export const CHOSEN_MODEL = 'deterministic-text-v2';
export const CHOSEN_EFFORT = 'high';
export const ANDROID_PROMPT = 'DSH_MOBILE_CANARY_ANDROID: synthetic emulator prompt.';
export const ANDROID_ANSWER = 'CANARY_SERVE_OK — deterministic real DSH; no external model.';
export const PROMPTS = {
  live: 'DSH_MOBILE_CANARY_LIVE: synthetic prompt; return CANARY_OK.',
  reconnect: 'DSH_MOBILE_CANARY_RECONNECT: synthetic prompt; complete while observer is disconnected.',
  cancel: 'DSH_MOBILE_CANARY_CANCEL: synthetic prompt; wait until explicitly cancelled.',
  mobile: 'DSH_MOBILE_CANARY_MOBILE: synthetic prompt through the real companion adapter.',
  mobileCancel: 'DSH_MOBILE_CANARY_MOBILE_CANCEL: synthetic companion cancellation test.',
} as const;
export const ANSWERS = {
  live: 'CANARY_OK — deterministic official LLM adapter; no external model.',
  reconnect: 'CANARY_RECONNECTED — completed while observation was disconnected.',
  cancel: 'CANARY_CANCEL_PARTIAL',
  mobile: 'CANARY_MOBILE_OK — normalized from the real DSH SessionController.',
  mobileCancel: 'CANARY_MOBILE_CANCEL_PARTIAL',
} as const;
type Kind = keyof typeof PROMPTS;

/** Implements the exact installed official LLM adapter seam, not a SessionController mock. */
export function createDeterministicAdapter(Base: typeof LlmAdapter) {
  return new class DeterministicAdapter extends Base {
    readonly events = new EventEmitter();
    readonly started: Kind[] = [];
    readonly finished: string[] = [];
    readonly aborted: string[] = [];
    readonly controls = new Map<string, () => void>();
    readonly served: { sessionId: string | undefined; requestId: string | undefined; prompt: string; outcome: string }[] = [];
    /** Model and effort each call really arrived with. */
    readonly requested: { sessionId: string | undefined; model: string; reasoningEffort: string | undefined }[] = [];
    calls = 0;
    active = 0;
    serve = false;

    providerInfo(provider: string) {
      assert.equal(provider, PROVIDER);
      return { id: provider, name: 'Isolated deterministic canary (no external LLM)' };
    }
    async listModels(provider: string) { return [await this.resolveModel(provider, MODEL), await this.resolveModel(provider, CHOSEN_MODEL)]; }
    async resolveModel(provider: string, model: string, signal?: AbortSignal): Promise<LlmResolvedModelInfo> {
      signal?.throwIfAborted();
      assert.equal(provider, PROVIDER);
      assert.ok(model === MODEL || model === CHOSEN_MODEL, 'Only the synthetic canary models exist');
      const reasoning = { efforts: [{ id: 'low', name: 'Low' }, { id: CHOSEN_EFFORT, name: 'High' }], defaultEffort: 'low' } as unknown as NonNullable<LlmResolvedModelInfo['reasoning']>;
      return { provider, id: model, name: model === MODEL ? 'Deterministic canary text' : 'Deterministic canary reasoning', inputModalities: ['text'], context: { contextWindow: 32768 }, defaultMaxTokens: 128,
        ...(model === CHOSEN_MODEL ? { reasoning } : {}) };
    }
    release(kind: Kind) { this.controls.get(kind)?.(); }
    releaseAll() { for (const release of this.controls.values()) release(); }

    async *stream(options: GenerateOptions): AsyncIterable<StreamChunk> {
      assert.equal(options.provider, PROVIDER);
      assert.ok(options.model === MODEL || options.model === CHOSEN_MODEL, 'Only the synthetic canary models exist');
      assert.equal(options.tools?.length ?? 0, 0, 'Canary must offer zero tools');
      // Runtime context is also model-visible as role=user. Select the actual
      // submitted user message (including caller-delivered subagent tasks), not
      // a later context projection; exact synthetic text admission stays below.
      const user = options.messages.findLast(message => message.role === 'user' && (message.source?.kind === 'user' || message.source?.kind === 'agent-message'));
      const textBlocks = user?.content.filter(block => block.type === 'text').map(block => block.text) ?? [];
      const joined = textBlocks.join('');
      const text = user?.source?.kind === 'agent-message' && textBlocks.length >= 2 && /^Agent .+ sent a message: $/.test(textBlocks[0])
        ? textBlocks.slice(1).join('')
        : joined;
      const kind = (Object.entries(PROMPTS).find(([, prompt]) => prompt === text)?.[0]) as Kind | undefined;
      assert.ok(kind !== undefined || this.serve && text === ANDROID_PROMPT, 'Only exact explicitly synthetic prompts are admitted');
      const key = kind ?? 'serve';
      const answer = kind === undefined ? ANDROID_ANSWER : ANSWERS[kind];
      const served = this.serve ? { sessionId: options.sessionId as string | undefined, requestId: user && 'source' in user && user.source?.kind === 'user' && 'rpcId' in user.source ? String(user.source.rpcId) : undefined, prompt: text, outcome: 'started' } : undefined;
      if (served) this.served.push(served);
      this.requested.push({ sessionId: options.sessionId as string | undefined, model: options.model, reasoningEffort: options.reasoningEffort as string | undefined });
      this.calls++;
      this.active++;
      try {
        options.signal?.throwIfAborted();
        yield { type: 'block-start', index: 0, blockType: 'text' };
        const partial = answer.slice(0, Math.min(20, answer.length));
        yield { type: 'text-delta', index: 0, text: partial };
        let release: () => void = () => {};
        const gate = new Promise<void>(resolve => { release = resolve; });
        const onAbort = () => release();
        options.signal?.addEventListener('abort', onAbort, { once: true });
        this.controls.set(key, release);
        if (kind !== undefined) this.started.push(kind);
        this.events.emit('started', key);
        try {
          if (this.serve && kind === undefined) {
            const timer = setTimeout(release, 200);
            try { await gate; } finally { clearTimeout(timer); }
          } else {
            if (options.signal?.aborted) release();
            await gate;
          }
        } finally {
          this.controls.delete(key);
          options.signal?.removeEventListener('abort', onAbort);
        }
        if (options.signal?.aborted) {
          this.aborted.push(key);
          if (served) served.outcome = 'aborted';
          yield { type: 'block-end', index: 0, block: { type: 'text', text: partial } };
          yield { type: 'finish', reason: { kind: 'aborted', failure: { code: 'ABORTED', message: 'Synthetic canary cancellation' } } };
          return;
        }
        yield { type: 'text-delta', index: 0, text: answer.slice(partial.length) };
        yield { type: 'block-end', index: 0, block: { type: 'text', text: answer } };
        yield { type: 'usage', usage: { inputTokens: 1, outputTokens: 1, totalTokens: 2 } };
        this.finished.push(key);
        if (served) served.outcome = 'stop';
        yield { type: 'finish', reason: { kind: 'stop' } };
      } finally {
        this.active--;
        this.events.emit('settled', key);
      }
    }
  }();
}

/** The connection plugin requires a browser signing record; keep only this NEW record in RAM. */
export function ephemeralBrowserCredentials(Base: typeof CredentialProvider) {
  return class EphemeralBrowserCredentials extends Base {
    private record: CredentialRecord | undefined;
    private assertBrowser(key: CredentialKey) { assert.equal(String(key), 'client-connection/browser-session'); }
    async resolve(): Promise<undefined> { throw new Error('Credential reference resolution is disabled in canary'); }
    async describe() { return { configured: false, writable: false }; }
    async set(): Promise<void> { throw new Error('Credential writes disabled in canary'); }
    async unset(): Promise<void> { throw new Error('Credential writes disabled in canary'); }
    async readRecord(key: CredentialKey) { this.assertBrowser(key); return this.record; }
    async describeRecord(key: CredentialKey) { this.assertBrowser(key); return { configured: this.record !== undefined, writable: true }; }
    async listRecords() { return []; }
    async modifyRecord(key: CredentialKey, mutate: (current: CredentialRecord | undefined) => Promise<CredentialRecord | undefined>) {
      this.assertBrowser(key);
      const next = await mutate(this.record);
      if (next !== undefined) this.record = next;
      return this.record;
    }
    async deleteRecord(key: CredentialKey) { this.assertBrowser(key); this.record = undefined; }
  };
}
