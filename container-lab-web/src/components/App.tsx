import { useCallback, useEffect, useReducer, useRef, useState } from 'react'

import { ConversationSocket, type ConnectionState } from '../api/conversationSocket'
import { api } from '../api/http'
import { initialState, reduce } from '../domain/conversationReducer'
import type { ContainerInfo, Conversation, EventEnvelope } from '../domain/events'
import { ChatView } from './ChatView'
import { ContainerPanel } from './ContainerPanel'

type Action = { type: 'event'; event: EventEnvelope } | { type: 'reset' } | { type: 'containers'; containers: ContainerInfo[] }

function reducer(state: typeof initialState, action: Action) {
  if (action.type === 'reset') {
    return initialState
  }

  if (action.type === 'containers') {
    return { ...state, containers: Object.fromEntries(action.containers.map((container) => [container.containerId, container])) }
  }

  return reduce(state, action.event)
}

export function App() {
  const [conversations, setConversations] = useState<Conversation[]>([])
  const [current, setCurrent] = useState<string>()
  const [state, dispatch] = useReducer(reducer, initialState)
  const [connection, setConnection] = useState<ConnectionState>('closed')
  const [error, setError] = useState<string>()
  const [pin, setPin] = useState(true)
  const [pricing, setPricing] = useState({ idleTimeoutSeconds: 1200, sessionPriceUsd: 0.03 })
  const socket = useRef<ConversationSocket>(undefined)

  const refresh = useCallback(() => api.conversations().then(setConversations), [])

  useEffect(() => {
    refresh().catch((e: Error) => setError(e.message))
  }, [refresh])

  useEffect(() => {
    if (!current) {
      return
    }

    dispatch({ type: 'reset' })
    api
      .containers(current)
      .then((panel) => {
        setPricing({ idleTimeoutSeconds: panel.idleTimeoutSeconds, sessionPriceUsd: panel.sessionPriceUsd })
        setPin(panel.pinDeployment)
      })
      .catch((e: Error) => setError(e.message))

    const channel = new ConversationSocket(current, 0, {
      onEvent: (event) => dispatch({ type: 'event', event }),
      onState: setConnection,
    })

    channel.connect()
    socket.current = channel

    return () => channel.close()
  }, [current])

  async function newConversation() {
    const conversation = await api.create()

    await refresh()
    setCurrent(conversation.id)
  }

  function send(text: string) {
    setError(undefined)
    socket.current
      ?.send('user.message', { text, pinDeployment: pin })
      .then(() => refresh())
      .catch((e: Error) => setError(e.message))
  }

  const title = conversations.find((conversation) => conversation.id === current)?.title ?? 'container-lab'

  return (
    <div className="layout">
      <nav className="sidebar">
        <div className="brand">
          <span className="logo" aria-hidden>
            ▣
          </span>
          container-lab
        </div>
        <button className="new" onClick={() => newConversation().catch((e: Error) => setError(e.message))}>
          + Nova conversa
        </button>
        <ul>
          {conversations.map((conversation) => (
            <li key={conversation.id}>
              <button className={conversation.id === current ? 'active' : ''} onClick={() => setCurrent(conversation.id)}>
                {conversation.title}
              </button>
            </li>
          ))}
        </ul>
      </nav>
      {current ? (
        <ChatView title={title} state={state} connection={connection} error={error} pin={pin} onPinChange={setPin} onSend={send} />
      ) : (
        <section className="chat empty">
          <h1>container-lab</h1>
          <p className="muted">Cada execução do code interpreter aparece com o container que a rodou: novo ou reaproveitado.</p>
          <button onClick={() => newConversation().catch((e: Error) => setError(e.message))}>Começar uma conversa</button>
          {error && <p className="alert alert-danger">{error}</p>}
        </section>
      )}
      {current && (
        <ContainerPanel
          containers={Object.values(state.containers)}
          idleTimeoutSeconds={pricing.idleTimeoutSeconds}
          sessionPriceUsd={pricing.sessionPriceUsd}
        />
      )}
    </div>
  )
}
