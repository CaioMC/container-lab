import type { CodeItem } from '../domain/conversationReducer'

const STATUS = { writing: 'escrevendo…', running: 'executando…', completed: 'concluído', failed: 'falhou' }

/** O código que o modelo rodou (em stream) e a saída: logs, status e tempo. */
export function CodeBlock({ item }: { item: CodeItem }) {
  return (
    <article className={`card code-card status-${item.status}`}>
      <header>
        <span className="icon" aria-hidden>
          {'</>'}
        </span>
        <strong>Python</strong>
        <span className={`chip status-chip-${item.status}`}>{STATUS[item.status]}</span>
        {item.seconds !== undefined && <span className="muted small">{item.seconds.toFixed(1)} s</span>}
      </header>
      <pre className="code">
        <code>{item.code || ' '}</code>
      </pre>
      {item.logs.some((log) => log.trim()) && (
        <pre className="logs" aria-label="logs">
          {item.logs.join('\n').trim()}
        </pre>
      )}
    </article>
  )
}
