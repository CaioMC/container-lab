import { useEffect, useState } from 'react'

import type { ContainerInfo } from '../domain/events'
import { clock, countdown, shortId } from '../domain/format'

interface ContainerPanelProps {
  containers: ContainerInfo[]
  idleTimeoutSeconds: number
  sessionPriceUsd: number
  now?: () => number
}

const STATUS = { ACTIVE: 'ativo', EXPIRED: 'expirado', LOST: 'recusado' }

/**
 * Ciclo de vida dos containers da conversa. Cada reuso é uma sessão de container que não precisou
 * ser aberta: é daí que sai a economia.
 */
export function ContainerPanel({ containers, idleTimeoutSeconds, sessionPriceUsd, now = Date.now }: ContainerPanelProps) {
  const [tick, setTick] = useState(now())

  useEffect(() => {
    const timer = setInterval(() => setTick(now()), 1000)

    return () => clearInterval(timer)
  }, [now])

  const reuses = containers.reduce((sum, container) => sum + container.reuses, 0)
  const executions = containers.reduce((sum, container) => sum + container.executions, 0)

  return (
    <aside className="panel" aria-label="Containers da conversa">
      <h2>Containers</h2>
      <dl className="summary">
        <div>
          <dt>abertos</dt>
          <dd data-testid="opened">{containers.length}</dd>
        </div>
        <div>
          <dt>execuções</dt>
          <dd>{executions}</dd>
        </div>
        <div>
          <dt>reusos</dt>
          <dd data-testid="reuses">{reuses}</dd>
        </div>
      </dl>
      <p className="saving small" data-testid="saving">
        {reuses} sessão(ões) de container evitada(s) ≈ US$ {(reuses * sessionPriceUsd).toFixed(2)}
        <span className="muted"> (US$ {sessionPriceUsd.toFixed(2)} por sessão de 1 GB)</span>
      </p>
      <p className="muted small">Expira após {Math.round(idleTimeoutSeconds / 60)} min sem uso.</p>
      {containers.length === 0 && <p className="muted small">Nenhum container ainda.</p>}
      <ol className="containers">
        {containers
          .slice()
          .reverse()
          .map((container) => (
            <li key={container.containerId} className={`container-row row-${container.status}`}>
              <header>
                <code title={container.containerId}>{shortId(container.containerId)}</code>
                <span className={`chip row-chip-${container.status}`}>{STATUS[container.status]}</span>
              </header>
              <dl>
                <dt>org</dt>
                <dd>{container.deployment?.replace(/^.*-(org-\d+)$/, '$1') ?? 'direta'}</dd>
                <dt>criado</dt>
                <dd>{clock(container.createdAt)}</dd>
                <dt>última atividade</dt>
                <dd>{clock(container.lastActivityAt)}</dd>
                <dt>expira em</dt>
                <dd>{container.status === 'ACTIVE' ? countdown(container.expiresAt, tick) : '—'}</dd>
                <dt>execuções</dt>
                <dd>{container.executions}</dd>
                <dt>reusos</dt>
                <dd>{container.reuses}</dd>
              </dl>
              {container.lostReason && <p className="danger small">{container.lostReason}</p>}
            </li>
          ))}
      </ol>
    </aside>
  )
}
