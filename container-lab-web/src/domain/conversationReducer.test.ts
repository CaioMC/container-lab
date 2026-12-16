import { initialState, reduce, type ConversationState } from './conversationReducer'
import type { EventEnvelope, EventType } from './events'

let seq = 0

function event(type: EventType, payload: Record<string, unknown>, turnId: string | null = 't1'): EventEnvelope {
  return { kind: 'event', seq: ++seq, conversationId: 'c1', turnId, type, at: '2026-12-16T12:00:00Z', payload }
}

function play(...events: EventEnvelope[]): ConversationState {
  return events.reduce(reduce, initialState)
}

describe('conversationReducer', () => {
  beforeEach(() => {
    seq = 0
  })

  it('monta o cartão do container, o código em stream com logs e os arquivos', () => {
    const state = play(
      event('message.user', { text: 'gere um PDF' }),
      event('turn.started', {}),
      event('container.opening', { mode: 'NEW', reason: 'primeira execução da conversa' }),
      event('container.ready', { containerId: 'cntr_a', deployment: 'gpt-5.4-mini-openai-org-1', reused: false, expiresAt: '2026-12-16T12:20:00Z', reuses: 0 }),
      event('code.started', { itemId: 'ci_1' }),
      event('code.delta', { itemId: 'ci_1', delta: 'print(' }),
      event('code.delta', { itemId: 'ci_1', delta: '1)' }),
      event('code.running', { itemId: 'ci_1' }),
      event('code.completed', { itemId: 'ci_1', status: 'completed', logs: ['1\n'], seconds: 1.2 }),
      event('assistant.delta', { delta: 'Pronto' }),
      event('file.ready', { fileId: 'cfile_1', filename: 'vendas.pdf', url: '/api/files/cfile_1', bytes: 3194, delivery: 'BASE64', seconds: 2.8 }),
      event('assistant.message', { text: 'Pronto: [vendas.pdf](/api/files/cfile_1)' }),
      event('turn.completed', { seconds: 9.8, reused: false }),
    )

    expect(state.items.map((item) => item.kind)).toEqual(['user', 'container', 'code', 'files', 'assistant', 'turnEnd'])
    expect(state.items[1]).toMatchObject({ mode: 'NEW', ready: { containerId: 'cntr_a', reused: false } })
    expect(state.items[2]).toMatchObject({ code: 'print(1)', status: 'completed', logs: ['1\n'], seconds: 1.2 })
    expect(state.items[3]).toMatchObject({ files: [{ filename: 'vendas.pdf', delivery: 'BASE64' }] })
    expect(state.items[4]).toMatchObject({ text: 'Pronto: [vendas.pdf](/api/files/cfile_1)', streaming: false })
    expect(state.activeTurn).toBeUndefined()
  })

  it('mostra o fallback no cartão quando o reuso é recusado', () => {
    const state = play(
      event('container.opening', { mode: 'REUSE', containerId: 'cntr_a', pinned: false, reason: 'container vivo', files: ['vendas.pdf'] }),
      event('container.fallback', { containerId: 'cntr_a', reason: "HTTP 404: Container with id 'cntr_a' not found." }),
      event('container.ready', { containerId: 'cntr_b', reused: false, expiresAt: '2026-12-16T12:20:00Z', reuses: 0 }),
    )

    expect(state.items[0]).toMatchObject({
      mode: 'REUSE',
      pinned: false,
      files: ['vendas.pdf'],
      fallback: { containerId: 'cntr_a' },
      ready: { containerId: 'cntr_b', reused: false },
    })
  })

  it('guarda o último estado de cada container para o painel', () => {
    const state = play(
      event('container.updated', { containerId: 'cntr_a', status: 'ACTIVE', executions: 1, reuses: 0 }, null),
      event('container.updated', { containerId: 'cntr_a', status: 'ACTIVE', executions: 3, reuses: 1 }, null),
      event('container.updated', { containerId: 'cntr_b', status: 'EXPIRED', executions: 1, reuses: 0 }, null),
    )

    expect(Object.keys(state.containers)).toEqual(['cntr_a', 'cntr_b'])
    expect(state.containers.cntr_a).toMatchObject({ executions: 3, reuses: 1 })
  })

  it('turno que falha libera o composer e guarda o motivo', () => {
    const state = play(event('turn.started', {}), event('turn.failed', { reason: 'OPENAI_API_KEY não configurada' }))

    expect(state.activeTurn).toBeUndefined()
    expect(state.items[0]).toMatchObject({ kind: 'turnEnd', ok: false, reason: 'OPENAI_API_KEY não configurada' })
  })
})
