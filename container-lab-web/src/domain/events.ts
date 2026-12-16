/**
 * Envelope do WebSocket (mesmo protocolo do Nexo). Tudo que o servidor conta vira `event` com
 * `seq`; o comando `user.message` recebe `ack` ou `nack`.
 */

export type EventType =
  | 'message.user'
  | 'turn.started'
  | 'container.opening'
  | 'container.fallback'
  | 'container.ready'
  | 'container.updated'
  | 'code.started'
  | 'code.delta'
  | 'code.done'
  | 'code.running'
  | 'code.completed'
  | 'file.ready'
  | 'file.failed'
  | 'assistant.delta'
  | 'assistant.message'
  | 'turn.completed'
  | 'turn.failed'

export interface EventEnvelope {
  kind: 'event'
  seq: number
  conversationId: string
  turnId: string | null
  type: EventType
  at: string
  payload: Record<string, unknown>
}

export interface AckMessage {
  kind: 'ack'
  commandId: string
  turnId?: string
}

export interface NackMessage {
  kind: 'nack'
  commandId?: string
  code: string
  message: string
}

export type ServerMessage = EventEnvelope | AckMessage | NackMessage

export type CommandType = 'user.message'

export interface Command {
  kind: 'command'
  id: string
  type: CommandType
  payload: Record<string, unknown>
}

export type ContainerStatus = 'ACTIVE' | 'EXPIRED' | 'LOST'

/** Uma linha do painel lateral (`container.updated` e `GET /api/conversations/{id}/containers`). */
export interface ContainerInfo {
  containerId: string
  deployment?: string
  status: ContainerStatus
  createdAt: string
  lastActivityAt: string
  expiresAt: string
  executions: number
  reuses: number
  lostReason?: string
}

export interface ContainerPanelData {
  idleTimeoutSeconds: number
  sessionPriceUsd: number
  pinDeployment: boolean
  containers: ContainerInfo[]
}

export interface Conversation {
  id: string
  title: string
  createdAt: string
}
