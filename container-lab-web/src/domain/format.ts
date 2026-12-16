/** `cntr_6b2276…f9c8` — o id inteiro fica no title. */
export function shortId(id: string): string {
  return id.length > 18 ? `${id.slice(0, 11)}…${id.slice(-4)}` : id
}

export function bytes(value: number): string {
  return value >= 1024 ? `${(value / 1024).toFixed(1)} KB` : `${value} B`
}

export function clock(iso: string): string {
  return new Date(iso).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

/** "12:34" até expirar; "expirado" quando passou. */
export function countdown(iso: string, now: number): string {
  const left = Math.round((new Date(iso).getTime() - now) / 1000)

  if (left <= 0) {
    return 'expirado'
  }

  return `${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`
}
