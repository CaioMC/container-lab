import type { ContainerPanelData, Conversation } from '../domain/events'

async function json<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw new Error(`O servidor respondeu ${response.status}`)
  }

  return (await response.json()) as T
}

export const api = {
  conversations: () => fetch('/api/conversations').then((r) => json<Conversation[]>(r)),
  create: () => fetch('/api/conversations', { method: 'POST' }).then((r) => json<Conversation>(r)),
  containers: (id: string) => fetch(`/api/conversations/${id}/containers`).then((r) => json<ContainerPanelData>(r)),
}
