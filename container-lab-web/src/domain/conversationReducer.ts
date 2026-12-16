import type { ContainerInfo, EventEnvelope } from './events'

export interface FileItem {
  fileId: string
  filename: string
  url?: string
  bytes?: number
  delivery?: 'DOWNLOAD' | 'BASE64'
  seconds?: number
  failed?: string
}

/** Cartão "container abrindo": a decisão, o fallback (se houve) e o que a API devolveu. */
export interface ContainerCardItem {
  kind: 'container'
  seq: number
  turnId: string
  mode: 'NEW' | 'REUSE'
  reason: string
  requested?: string
  pinned: boolean
  files: string[]
  fallback?: { containerId: string; reason: string }
  ready?: { containerId: string; deployment?: string; reused: boolean; expiresAt: string; reuses: number }
}

export interface CodeItem {
  kind: 'code'
  seq: number
  itemId: string
  code: string
  status: 'writing' | 'running' | 'completed' | 'failed'
  logs: string[]
  seconds?: number
}

export type TimelineItem =
  | { kind: 'user'; seq: number; text: string; pinDeployment?: boolean }
  | ContainerCardItem
  | CodeItem
  | { kind: 'files'; seq: number; turnId: string; files: FileItem[] }
  | { kind: 'assistant'; seq: number; turnId: string; text: string; streaming: boolean }
  | {
      kind: 'turnEnd'
      seq: number
      ok: boolean
      seconds: number
      reason?: string
      reused?: boolean
      inputTokens?: number
      outputTokens?: number
    }

export interface ConversationState {
  items: TimelineItem[]
  activeTurn?: string
  containers: Record<string, ContainerInfo>
}

export const initialState: ConversationState = { items: [], containers: {} }

/**
 * Monta a linha do tempo a partir dos eventos numerados. Puro: o mesmo histórico (replay por
 * `lastSeq`) sempre dá a mesma tela.
 */
export function reduce(state: ConversationState, event: EventEnvelope): ConversationState {
  const p = event.payload
  const turnId = event.turnId ?? ''

  switch (event.type) {
    case 'message.user':
      return push(state, { kind: 'user', seq: event.seq, text: String(p.text), pinDeployment: p.pinDeployment as boolean | undefined })
    case 'turn.started':
      return { ...state, activeTurn: turnId }
    case 'container.opening':
      return push(state, {
        kind: 'container',
        seq: event.seq,
        turnId,
        mode: p.mode as 'NEW' | 'REUSE',
        reason: String(p.reason ?? ''),
        requested: p.containerId as string | undefined,
        pinned: Boolean(p.pinned),
        files: (p.files as string[] | undefined) ?? [],
      })
    case 'container.fallback':
      return updateCard(state, turnId, (card) => ({
        ...card,
        fallback: { containerId: String(p.containerId), reason: String(p.reason) },
      }))
    case 'container.ready':
      return updateCard(state, turnId, (card) => ({
        ...card,
        ready: {
          containerId: String(p.containerId),
          deployment: p.deployment as string | undefined,
          reused: Boolean(p.reused),
          expiresAt: String(p.expiresAt),
          reuses: Number(p.reuses ?? 0),
        },
      }))
    case 'container.updated':
      return { ...state, containers: { ...state.containers, [String(p.containerId)]: p as unknown as ContainerInfo } }
    case 'code.started':
      return push(state, { kind: 'code', seq: event.seq, itemId: String(p.itemId), code: '', status: 'writing', logs: [] })
    case 'code.delta':
      return updateCode(state, String(p.itemId), (code) => ({ ...code, code: code.code + String(p.delta) }))
    case 'code.done':
      return updateCode(state, String(p.itemId), (code) => ({ ...code, code: String(p.code) }))
    case 'code.running':
      return updateCode(state, String(p.itemId), (code) => ({ ...code, status: 'running' }))
    case 'code.completed':
      return updateCode(state, String(p.itemId), (code) => ({
        ...code,
        status: p.status === 'completed' ? 'completed' : 'failed',
        logs: (p.logs as string[] | undefined) ?? [],
        seconds: p.seconds as number | undefined,
      }))
    case 'file.ready':
    case 'file.failed':
      return addFile(state, event.seq, turnId, {
        fileId: String(p.fileId),
        filename: String(p.filename),
        url: p.url as string | undefined,
        bytes: p.bytes as number | undefined,
        delivery: p.delivery as FileItem['delivery'],
        seconds: p.seconds as number | undefined,
        failed: event.type === 'file.failed' ? String(p.reason) : undefined,
      })
    case 'assistant.delta':
      return appendAssistant(state, event.seq, turnId, String(p.delta))
    case 'assistant.message':
      return finishAssistant(state, event.seq, turnId, String(p.text))
    case 'turn.completed':
      return {
        ...push(state, {
          kind: 'turnEnd',
          seq: event.seq,
          ok: true,
          seconds: Number(p.seconds),
          reused: Boolean(p.reused),
          inputTokens: p.inputTokens as number | undefined,
          outputTokens: p.outputTokens as number | undefined,
        }),
        activeTurn: undefined,
      }
    case 'turn.failed':
      return {
        ...push(state, { kind: 'turnEnd', seq: event.seq, ok: false, seconds: Number(p.seconds ?? 0), reason: String(p.reason) }),
        activeTurn: undefined,
      }
    default:
      return state
  }
}

function push(state: ConversationState, item: TimelineItem): ConversationState {
  return { ...state, items: [...state.items, item] }
}

function updateCard(state: ConversationState, turnId: string, change: (card: ContainerCardItem) => ContainerCardItem) {
  const index = state.items.findLastIndex((item) => item.kind === 'container' && item.turnId === turnId)

  return index < 0 ? state : replace(state, index, change(state.items[index] as ContainerCardItem))
}

function updateCode(state: ConversationState, itemId: string, change: (code: CodeItem) => CodeItem) {
  const index = state.items.findLastIndex((item) => item.kind === 'code' && item.itemId === itemId)

  return index < 0 ? state : replace(state, index, change(state.items[index] as CodeItem))
}

function addFile(state: ConversationState, seq: number, turnId: string, file: FileItem) {
  const last = state.items.at(-1)

  if (last?.kind === 'files' && last.turnId === turnId) {
    return replace(state, state.items.length - 1, { ...last, files: [...last.files, file] })
  }

  return push(state, { kind: 'files', seq, turnId, files: [file] })
}

function appendAssistant(state: ConversationState, seq: number, turnId: string, delta: string) {
  const last = state.items.at(-1)

  if (last?.kind === 'assistant' && last.streaming && last.turnId === turnId) {
    return replace(state, state.items.length - 1, { ...last, text: last.text + delta })
  }

  return push(state, { kind: 'assistant', seq, turnId, text: delta, streaming: true })
}

/** A mensagem final substitui o texto em stream (ela já vem com os links de download). */
function finishAssistant(state: ConversationState, seq: number, turnId: string, text: string) {
  const items = state.items.filter((item) => !(item.kind === 'assistant' && item.streaming && item.turnId === turnId))

  return { ...state, items: [...items, { kind: 'assistant' as const, seq, turnId, text, streaming: false }] }
}

function replace(state: ConversationState, index: number, item: TimelineItem): ConversationState {
  const items = state.items.slice()

  items[index] = item

  return { ...state, items }
}
