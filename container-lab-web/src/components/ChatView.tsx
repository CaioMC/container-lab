import { useEffect, useRef } from 'react'

import type { ConnectionState } from '../api/conversationSocket'
import type { ConversationState, TimelineItem } from '../domain/conversationReducer'
import { CodeBlock } from './CodeBlock'
import { Composer } from './Composer'
import { ContainerCard } from './ContainerCard'
import { FileList } from './FileList'
import { MessageText } from './MessageText'

interface ChatViewProps {
  title: string
  state: ConversationState
  connection: ConnectionState
  error?: string
  pin: boolean
  onPinChange: (pin: boolean) => void
  onSend: (text: string) => void
}

export function ChatView({ title, state, connection, error, pin, onPinChange, onSend }: ChatViewProps) {
  const end = useRef<HTMLDivElement>(null)

  useEffect(() => {
    end.current?.scrollIntoView?.({ block: 'end' })
  }, [state.items.length, state.items.at(-1)])

  return (
    <section className="chat">
      <header className="chat-header">
        <h1>{title}</h1>
        <span className={`connection connection-${connection}`}>{connection === 'open' ? 'ao vivo' : connection}</span>
      </header>
      <div className="timeline" aria-live="polite">
        {state.items.length === 0 && (
          <p className="muted center">Peça algo que rode Python: “gere um PDF com um relatório de vendas fictício”.</p>
        )}
        {state.items.map((item) => (
          <Item key={`${item.kind}-${item.seq}`} item={item} />
        ))}
        <div ref={end} />
      </div>
      {error && <p className="alert alert-danger">{error}</p>}
      <Composer busy={Boolean(state.activeTurn)} disabled={connection !== 'open'} pin={pin} onPinChange={onPinChange} onSend={onSend} />
    </section>
  )
}

function Item({ item }: { item: TimelineItem }) {
  switch (item.kind) {
    case 'user':
      return <div className="bubble bubble-user">{item.text}</div>
    case 'container':
      return <ContainerCard card={item} />
    case 'code':
      return <CodeBlock item={item} />
    case 'files':
      return <FileList files={item.files} />
    case 'assistant':
      return (
        <div className={`bubble bubble-assistant ${item.streaming ? 'streaming' : ''}`}>
          <MessageText text={item.text} />
        </div>
      )
    case 'turnEnd':
      return (
        <p className={`turn-end small ${item.ok ? 'muted' : 'danger'}`}>
          {item.ok
            ? `Turno em ${item.seconds.toFixed(1)} s · container ${item.reused ? 'reaproveitado' : 'novo'} · ${item.inputTokens ?? 0} tokens de entrada, ${item.outputTokens ?? 0} de saída`
            : `Turno falhou: ${item.reason}`}
        </p>
      )
  }
}
