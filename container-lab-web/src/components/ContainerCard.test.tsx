import { render, screen } from '@testing-library/react'

import type { ContainerCardItem } from '../domain/conversationReducer'
import { ContainerCard } from './ContainerCard'

function card(overrides: Partial<ContainerCardItem>): ContainerCardItem {
  return { kind: 'container', seq: 1, turnId: 't1', mode: 'NEW', reason: 'primeira execução da conversa', pinned: false, files: [], ...overrides }
}

describe('ContainerCard', () => {
  it('container novo não fala de roteamento', () => {
    render(<ContainerCard card={card({ ready: { containerId: 'cntr_a', reused: false, expiresAt: '2026-12-16T12:20:00Z', reuses: 0 } })} />)

    expect(screen.getByText('Container novo')).toBeInTheDocument()
    expect(screen.queryByText(/roteamento fixo/)).not.toBeInTheDocument()
  })

  it('reuso recusado mostra o motivo do fallback', () => {
    render(
      <ContainerCard
        card={card({
          mode: 'REUSE',
          requested: 'cntr_a',
          pinned: false,
          fallback: { containerId: 'cntr_a', reason: "HTTP 404: Container with id 'cntr_a' not found." },
        })}
      />,
    )

    expect(screen.getByText('sem roteamento fixo')).toBeInTheDocument()
    expect(screen.getByTestId('fallback')).toHaveTextContent('HTTP 404')
  })
})
