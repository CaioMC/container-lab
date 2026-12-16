import { render, screen } from '@testing-library/react'

import type { ContainerInfo } from '../domain/events'
import { ContainerPanel } from './ContainerPanel'

const NOW = Date.parse('2026-12-16T12:05:00Z')

function container(overrides: Partial<ContainerInfo>): ContainerInfo {
  return {
    containerId: 'cntr_6b227686da088193b5dba5fd7e61f9c808da66699538a11f',
    deployment: 'gpt-5.4-mini-openai-org-2',
    status: 'ACTIVE',
    createdAt: '2026-12-16T12:00:00Z',
    lastActivityAt: '2026-12-16T12:02:00Z',
    expiresAt: '2026-12-16T12:22:00Z',
    executions: 8,
    reuses: 1,
    ...overrides,
  }
}

describe('ContainerPanel', () => {
  it('soma reusos e estima a economia pelo preço da sessão', () => {
    render(
      <ContainerPanel
        containers={[container({}), container({ containerId: 'cntr_b', status: 'LOST', reuses: 2, lostReason: 'HTTP 404' })]}
        idleTimeoutSeconds={1200}
        sessionPriceUsd={0.03}
        now={() => NOW}
      />,
    )

    expect(screen.getByTestId('opened')).toHaveTextContent('2')
    expect(screen.getByTestId('reuses')).toHaveTextContent('3')
    expect(screen.getByTestId('saving')).toHaveTextContent('3 sessão(ões) de container evitada(s) ≈ US$ 0.09')
    expect(screen.getByText('17:00')).toBeInTheDocument()
    expect(screen.getAllByText('org-2')).toHaveLength(2)
    expect(screen.getByText('HTTP 404')).toBeInTheDocument()
  })
})
