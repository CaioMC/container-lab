import type { ContainerCardItem } from '../domain/conversationReducer'
import { shortId } from '../domain/format'

/** Cartão "container abrindo": id, novo ou reaproveitado, status e o porquê. */
export function ContainerCard({ card }: { card: ContainerCardItem }) {
  const ready = card.ready
  const status = !ready ? 'abrindo…' : ready.reused ? 'reaproveitado' : 'novo'
  const tone = !ready ? 'pending' : ready.reused ? 'reused' : 'new'

  return (
    <article className={`card container-card tone-${tone}`} data-testid="container-card">
      <header>
        <span className="icon" aria-hidden>
          ▣
        </span>
        <strong>Container {status}</strong>
        {ready && <code title={ready.containerId}>{shortId(ready.containerId)}</code>}
        {ready?.deployment && <span className="chip">{ready.deployment.replace(/^.*-(org-\d+)$/, '$1')}</span>}
        {card.mode === 'REUSE' && (
          <span className={`chip ${card.pinned ? 'chip-ok' : 'chip-warn'}`}>{card.pinned ? 'roteamento fixo' : 'sem roteamento fixo'}</span>
        )}
      </header>
      <p className="muted small">
        {card.mode === 'REUSE' ? 'Pedido: reaproveitar ' : 'Pedido: container novo · '}
        {card.mode === 'REUSE' && <code>{shortId(card.requested ?? '')}</code>} {card.reason}
      </p>
      {card.files.length > 0 && <p className="muted small">Já em /mnt/data: {card.files.join(', ')}</p>}
      {card.fallback && (
        <p className="alert alert-warning small" data-testid="fallback">
          Reuso recusado ({card.fallback.reason}). Seguiu com um container novo.
        </p>
      )}
      {ready && (
        <p className="muted small">
          Expira às {new Date(ready.expiresAt).toLocaleTimeString('pt-BR')} se ficar parado · reusos: {ready.reuses}
        </p>
      )}
    </article>
  )
}
