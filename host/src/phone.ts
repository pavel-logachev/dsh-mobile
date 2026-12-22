import { HostError } from './errors.ts';

export const HOST_VERSION = '1.0.0';
export interface PhoneCapabilities { steer: boolean; queue: boolean; rename: boolean; models: boolean; createModelSelection?: boolean; teamMode?: boolean; deliverables?: boolean; localFiles?: boolean; statistics?: boolean; questions: boolean; questionSkip?: boolean; fileDownload?: boolean; attachments: boolean }
export interface PresentedDeliverable { id: string; name: string; description?: string }
export interface DeliverableContent extends PresentedDeliverable { text: string; lines: number; eof: boolean; bytes?: number }
/** One followed local-file link: only the basename and bounded text cross the wire. */
export interface LocalFileContent { name: string; text: string; lines: number; eof: boolean; bytes?: number }
export interface SessionStatsProjection {
  turns: number; steps: number; llmMs: number; toolMs: number; ttftMs: number; ttftSteps: number; decodeMs: number; decodeTokens: number;
}
export interface TokenUsageProjection { uncachedInputTokens: number; outputTokens: number; cacheReadTokens: number; cacheWriteTokens: number }
export interface ContextPressureProjection { pressureTokens?: number; projectedTokens?: number; contextWindow?: number }
export interface CostRates { peak: number; offPeak: number }
export interface SessionCostProjection {
  usd: number; peakUsd: number; offPeakUsd: number; unpricedTokens: number;
  uncachedInputUsd?: number; cacheReadUsd?: number; cacheWriteUsd?: number; outputUsd?: number;
  model?: string | null; rates?: { cacheHit: CostRates; cacheMiss: CostRates; output: CostRates } | null;
}
/** Bounded, path-free numeric projections from DSH; optional sessionCost comes from the optional local pricing plugin. */
export interface SessionStatistics {
  sessionStats?: SessionStatsProjection; tokenUsage?: TokenUsageProjection;
  contextPressure?: ContextPressureProjection; sessionCost?: SessionCostProjection;
}
function finiteNonNegative(value: unknown): value is number { return typeof value === 'number' && Number.isFinite(value) && value >= 0; }
function nonNegativeInteger(value: unknown): value is number { return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0; }
/** Project only numeric statistics from a trusted DSH projection carrier; never copy arbitrary keys or NaN. */
export function projectStatistics(value: unknown): SessionStatistics | undefined {
  const root = record(value); if (!root) return undefined;
  const out: SessionStatistics = {};
  const stats = record(root.sessionStats);
  if (stats && nonNegativeInteger(stats.turns) && nonNegativeInteger(stats.steps) && finiteNonNegative(stats.llmMs) && finiteNonNegative(stats.toolMs) &&
      finiteNonNegative(stats.ttftMs) && nonNegativeInteger(stats.ttftSteps) && finiteNonNegative(stats.decodeMs) && nonNegativeInteger(stats.decodeTokens)) {
    out.sessionStats = { turns: stats.turns, steps: stats.steps, llmMs: stats.llmMs, toolMs: stats.toolMs, ttftMs: stats.ttftMs, ttftSteps: stats.ttftSteps, decodeMs: stats.decodeMs, decodeTokens: stats.decodeTokens };
  }
  const usage = record(root.tokenUsage);
  if (usage && [usage.uncachedInputTokens, usage.cacheReadTokens, usage.cacheWriteTokens, usage.outputTokens].every(nonNegativeInteger)) {
    out.tokenUsage = { uncachedInputTokens: usage.uncachedInputTokens as number, cacheReadTokens: usage.cacheReadTokens as number, cacheWriteTokens: usage.cacheWriteTokens as number, outputTokens: usage.outputTokens as number };
  }
  const pressure = record(root.contextPressure);
  if (pressure) {
    const item: ContextPressureProjection = {};
    for (const key of ['pressureTokens', 'projectedTokens', 'contextWindow'] as const) if (nonNegativeInteger(pressure[key])) item[key] = pressure[key] as number;
    if (Object.keys(item).length) out.contextPressure = item;
  }
  const cost = record(root.sessionCost);
  if (cost && finiteNonNegative(cost.usd) && finiteNonNegative(cost.peakUsd) && finiteNonNegative(cost.offPeakUsd) && nonNegativeInteger(cost.unpricedTokens)) {
    const projected: SessionCostProjection = { usd: cost.usd, peakUsd: cost.peakUsd, offPeakUsd: cost.offPeakUsd, unpricedTokens: cost.unpricedTokens };
    for (const key of ['uncachedInputUsd', 'cacheReadUsd', 'cacheWriteUsd', 'outputUsd'] as const) if (finiteNonNegative(cost[key])) projected[key] = cost[key] as number;
    if (cost.model === null) projected.model = null;
    else if (typeof cost.model === 'string' && cost.model.length > 0 && cost.model.length <= 256 && !/[\x00-\x1f\x7f]/.test(cost.model)) projected.model = cost.model;
    if (cost.rates === null) projected.rates = null;
    else {
      const rates = record(cost.rates); const groups = ['cacheHit', 'cacheMiss', 'output'] as const;
      if (rates && groups.every(key => { const group = record(rates[key]); return group !== undefined && finiteNonNegative(group.peak) && finiteNonNegative(group.offPeak); })) {
        projected.rates = { cacheHit: { peak: record(rates.cacheHit)!.peak as number, offPeak: record(rates.cacheHit)!.offPeak as number },
          cacheMiss: { peak: record(rates.cacheMiss)!.peak as number, offPeak: record(rates.cacheMiss)!.offPeak as number },
          output: { peak: record(rates.output)!.peak as number, offPeak: record(rates.output)!.offPeak as number } };
      }
    }
    out.sessionCost = projected;
  }
  return Object.keys(out).length ? out : undefined;
}
export type Delivery = 'queue' | 'steer';
export interface AttachmentRef { id: string; name: string; size: number; mime: string; kind: 'image' | 'file' }
export interface QuestionItem { id: string; header?: string; question: string; detail?: string; options: { label: string; displayLabel?: string; description?: string; recommended?: boolean }[]; multiSelect: boolean; allowFreeText: boolean }
export interface PendingQuestion { callId: string; state: 'open' | 'continued'; questions: QuestionItem[] }
export interface QuestionAnswer { answers: { id: string; selected: string[]; custom?: string }[] }
export interface QueueItem { id: string; text: string; delivery: Delivery; requestId?: string; attachments?: AttachmentRef[] }
export interface SessionModel { provider: string; id: string; reasoningEffort?: string }
export interface ResolvedQuestion { callId: string; outcome: 'answered' | 'skipped'; answers: QuestionAnswer['answers'] }
export interface ModelSelection { provider: string; model: string; reasoningEffort?: string }
export interface ModelCatalog { items: { provider: string; id: string; name: string; supportsImages: boolean | null; reasoningEfforts?: { id: string; name: string }[]; defaultEffort?: string }[]; default?: ModelSelection }
export type SessionMutation = { kind: 'queue'; itemId: string; action: 'steer' | 'remove' } | { kind: 'rename'; title: string } | { kind: 'teamMode'; enabled: boolean } | ({ kind: 'model' } & ModelSelection) | ({ kind: 'answer'; callId: string } & ({ answer: QuestionAnswer; skip?: never } | { skip: true; answer?: never }));
/** Server-owned staged value, never accepted as a client-supplied durable reference. */
export type UpstreamAttachmentPart = { type: 'file'; receiptId: string } | { type: 'image'; mediaType: ImageMime; data: string; name?: string };
export interface UploadedAttachment { ref: AttachmentRef; upstream: UpstreamAttachmentPart }
export interface PromptOptions { delivery: Delivery; attachments?: UploadedAttachment[] }
export const UPLOAD_LIMIT = 20 * 1024 * 1024;
export const IMAGE_MIMES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif'] as const;
export type ImageMime = typeof IMAGE_MIMES[number];
export const UPLOAD_MIMES = [...IMAGE_MIMES, 'application/octet-stream', 'application/pdf', 'text/plain'];
export function record(value: unknown): Record<string, unknown> | undefined { return value !== null && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : undefined; }
export function strict(body: Record<string, unknown>, allowed: string[], required = allowed): void {
  if (Object.keys(body).some(key => !allowed.includes(key)) || required.some(key => !(key in body))) throw new HostError('invalid_request');
}
export function identifier(value: unknown): value is string { return typeof value === 'string' && value.length > 0 && Buffer.byteLength(value) <= 256 && !/[\x00-\x1f\x7f]/.test(value); }
export function answerSyntax(value: unknown): QuestionAnswer {
  const body = record(value); if (!body) throw new HostError('invalid_request'); strict(body, ['answers']);
  if (!Array.isArray(body.answers) || body.answers.length < 1 || body.answers.length > 20) throw new HostError('invalid_request');
  const answers = body.answers.map(value => {
    const item = record(value); if (!item) throw new HostError('invalid_request'); strict(item, ['id', 'selected', 'custom'], ['id', 'selected']);
    if (!identifier(item.id) || !Array.isArray(item.selected) || item.selected.length > 100 || item.selected.some(s => typeof s !== 'string' || Buffer.byteLength(s) > 4096) || new Set(item.selected).size !== item.selected.length || (item.custom !== undefined && (typeof item.custom !== 'string' || !item.custom.trim() || Buffer.byteLength(item.custom) > 32768 || item.custom.includes('\0')))) throw new HostError('invalid_request');
    return { id: item.id, selected: item.selected as string[], ...(item.custom !== undefined ? { custom: item.custom as string } : {}) };
  });
  if (new Set(answers.map(a => a.id)).size !== answers.length) throw new HostError('invalid_request');
  return { answers };
}
export function validateAnswer(pending: PendingQuestion, answer: QuestionAnswer): void {
  if (answer.answers.length !== pending.questions.length) throw new HostError('invalid_request');
  for (const q of pending.questions) {
    const a = answer.answers.find(a => a.id === q.id);
    if (!a || a.selected.some(s => !q.options.some(o => o.label === s)) || (!q.multiSelect && a.selected.length + (a.custom ? 1 : 0) > 1) || (!q.allowFreeText && a.custom !== undefined)) throw new HostError('invalid_request');
  }
}
export function parseModelSelection(value: unknown): ModelSelection {
  const body = record(value);
  if (!body) throw new HostError('invalid_request');
  strict(body, ['provider', 'model', 'reasoningEffort'], ['provider', 'model']);
  if (!identifier(body.provider) || !identifier(body.model) || (body.reasoningEffort !== undefined && !identifier(body.reasoningEffort))) throw new HostError('invalid_request');
  return { provider: body.provider, model: body.model, ...(body.reasoningEffort !== undefined ? { reasoningEffort: body.reasoningEffort as string } : {}) };
}
export function parseMutation(route: string, body: Record<string, unknown>): SessionMutation {
  switch (route) {
    case 'queue': strict(body, ['requestId', 'itemId', 'action']); if (!identifier(body.itemId) || !['steer', 'remove'].includes(body.action as string)) break; return { kind: 'queue', itemId: body.itemId, action: body.action as 'steer' | 'remove' };
    case 'title': strict(body, ['requestId', 'title']); if (typeof body.title !== 'string' || !body.title.trim() || Buffer.byteLength(body.title) > 256 || /[\x00-\x1f\x7f]/.test(body.title)) break; return { kind: 'rename', title: body.title.trim() };
    case 'team-mode': strict(body, ['requestId', 'enabled']); if (typeof body.enabled !== 'boolean') break; return { kind: 'teamMode', enabled: body.enabled };
    case 'model': strict(body, ['requestId', 'provider', 'model', 'reasoningEffort'], ['requestId', 'provider', 'model']); if (!identifier(body.provider) || !identifier(body.model) || (body.reasoningEffort !== undefined && !identifier(body.reasoningEffort))) break; return { kind: 'model', provider: body.provider, model: body.model, ...(body.reasoningEffort !== undefined ? { reasoningEffort: body.reasoningEffort as string } : {}) };
    case 'answers': strict(body, ['requestId', 'callId', 'answer', 'skip'], ['requestId', 'callId']); if (!identifier(body.callId)) break;
      if (body.skip === true && body.answer === undefined) return { kind: 'answer', callId: body.callId, skip: true };
      if (body.skip !== undefined || body.answer === undefined) break;
      return { kind: 'answer', callId: body.callId, answer: answerSyntax(body.answer) };
    default: throw new HostError('not_found');
  }
  throw new HostError('invalid_request');
}
/** Display only: the original label remains the exact upstream answer token. */
export function recommendedLabel(label: string): { displayLabel: string; recommended: boolean } {
  const suffix = /\s*(?:\(\s*(?:recommended|推荐)\s*\)|（\s*(?:recommended|推荐)\s*）|\[\s*(?:recommended|推荐)\s*\]|［\s*(?:recommended|推荐)\s*］)\s*$/i;
  return { displayLabel: label.replace(suffix, ''), recommended: suffix.test(label) };
}
/** Explicit projection: upstream tool payloads, host paths and arbitrary metadata cannot leak. */
export function questionsOf(value: unknown): PendingQuestion[] {
  if (!Array.isArray(value) || value.length > 20) return [];
  return value.flatMap(raw => {
    const p = record(raw);
    if (!p || !identifier(p.callId) || !['open', 'continued'].includes(p.state as string) || !Array.isArray(p.questions) || !p.questions.length || p.questions.length > 20) return [];
    const questions: QuestionItem[] = [];
    for (const raw of p.questions) {
      const q = record(raw); if (!q || !identifier(q.id) || typeof q.question !== 'string' || Buffer.byteLength(q.question) > 32768 || (q.header !== undefined && typeof q.header !== 'string') || (q.detail !== undefined && typeof q.detail !== 'string')) return [];
      const options: QuestionItem['options'] = [];
      if (q.options !== undefined && (!Array.isArray(q.options) || q.options.length > 100)) return [];
      for (const raw of (q.options ?? []) as unknown[]) { const o = record(raw); if (!o || typeof o.label !== 'string' || (o.description !== undefined && typeof o.description !== 'string')) return []; options.push({ label: o.label, ...recommendedLabel(o.label), ...(o.description !== undefined ? { description: o.description as string } : {}) }); }
      questions.push({ id: q.id, question: q.question, ...(q.header !== undefined ? { header: q.header as string } : {}), ...(q.detail !== undefined ? { detail: q.detail as string } : {}), options, multiSelect: q.multiSelect === true, allowFreeText: true });
    }
    return [{ callId: p.callId, state: p.state as 'open' | 'continued', questions }];
  });
}
/** Display metadata is not an authority token; bound it by UTF-8 code points. */
export function attachmentName(name: string): string {
  let result = '', bytes = 0;
  for (const point of name) { const size = Buffer.byteLength(point); if (bytes + size > 256) break; result += point; bytes += size; }
  return result;
}
/** Deliberately small passive-content allowlist, shared by metadata and inference. */
export function safeFileMime(name: string, declared?: unknown): string {
  if (/\.(?:exe|com|bat|cmd|ps1|sh|msi|dll|scr|js|mjs|cjs|html?|xhtml|svg|hta)$/i.test(name)) return 'application/octet-stream';
  if (declared === 'application/pdf' || declared === 'text/plain') return declared;
  if (/\.pdf$/i.test(name)) return 'application/pdf';
  if (/\.(?:txt|log|csv|md)$/i.test(name)) return 'text/plain';
  return 'application/octet-stream';
}
export function attachmentRefs(content: unknown): AttachmentRef[] {
  if (!Array.isArray(content)) return [];
  return content.flatMap(raw => { const p = record(raw), a = record(p?.attachment); if (!a || !identifier(a.attachmentId) || !Number.isSafeInteger(a.bytes) || (a.bytes as number) < 0 || !['image', 'file'].includes(p?.type as string)) return [];
    return [{ id: a.attachmentId, name: typeof a.name === 'string' ? attachmentName(a.name.split(/[\\/]/).at(-1)!) : 'image', size: a.bytes as number, mime: p!.type === 'image' && IMAGE_MIMES.includes(a.mediaType as ImageMime) ? a.mediaType as string : safeFileMime(typeof a.name === 'string' ? a.name : '', a.mediaType ?? a.mime), kind: p!.type as 'image' | 'file' }]; });
}
export function safeAttachmentRefs(value: unknown): AttachmentRef[] {
  if (!Array.isArray(value) || value.length > 100) throw new HostError('internal_error');
  return value.map(raw => {
    const a = record(raw);
    if (!a || !identifier(a.id) || typeof a.name !== 'string' || /[\\/\x00-\x1f\x7f]/.test(a.name) || !Number.isSafeInteger(a.size) || (a.size as number) < 0 || !['image', 'file'].includes(a.kind as string) || typeof a.mime !== 'string' || !UPLOAD_MIMES.includes(a.mime)) throw new HostError('internal_error');
    return { id: a.id, name: attachmentName(a.name), size: a.size as number, mime: a.mime, kind: a.kind as 'image' | 'file' };
  });
}
export function safeQueue(value: unknown): QueueItem[] {
  if (!Array.isArray(value) || value.length > 100) throw new HostError('internal_error');
  return value.map(raw => { const q = record(raw); if (!q || !identifier(q.id) || typeof q.text !== 'string' || !['queue', 'steer'].includes(q.delivery as string)) throw new HostError('internal_error');
    return { id: q.id, text: q.text, delivery: q.delivery as Delivery, ...(typeof q.requestId === 'string' ? { requestId: q.requestId } : {}), ...(q.attachments !== undefined ? { attachments: safeAttachmentRefs(q.attachments) } : {}) };
  });
}
export function queueOf(value: unknown): QueueItem[] {
  const inbox = record(value); const result: QueueItem[] = [];
  for (const [target, delivery] of [['next-turn', 'queue'], ['next-step', 'steer']] as const) {
    if (!Array.isArray(inbox?.[target]) || (inbox[target] as unknown[]).length > 100) continue;
    for (const raw of inbox[target] as unknown[]) { const m = record(raw), source = record(m?.source); if (!m || !identifier(m.id) || !Array.isArray(m.content) || source?.kind !== 'user') continue;
      result.push({ id: m.id, delivery, text: m.content.map(p => record(p)?.type === 'text' && typeof record(p)?.text === 'string' ? record(p)!.text : '').join(''), ...(typeof source.rpcId === 'string' ? { requestId: source.rpcId } : {}), attachments: attachmentRefs(m.content) }); }
  }
  return result;
}
