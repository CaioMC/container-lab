import { useState } from 'react'

interface ComposerProps {
  busy: boolean
  disabled: boolean
  pin: boolean
  onPinChange: (pin: boolean) => void
  onSend: (text: string) => void
}

export function Composer({ busy, disabled, pin, onPinChange, onSend }: ComposerProps) {
  const [text, setText] = useState('')

  function submit(event: React.FormEvent) {
    event.preventDefault()

    if (!text.trim() || busy || disabled) {
      return
    }

    onSend(text.trim())
    setText('')
  }

  return (
    <form className="composer" onSubmit={submit}>
      <textarea
        aria-label="Mensagem"
        placeholder="Peça um relatório, um gráfico, um PDF, um Word…"
        value={text}
        rows={2}
        onChange={(event) => setText(event.target.value)}
        onKeyDown={(event) => {
          if (event.key === 'Enter' && !event.shiftKey) {
            submit(event)
          }
        }}
      />
      <div className="composer-actions">
        <label className="toggle" title="Pede ao proxy o mesmo deployment (org) que criou o container">
          <input type="checkbox" checked={pin} onChange={(event) => onPinChange(event.target.checked)} />
          Roteamento fixo
        </label>
        <button type="submit" disabled={busy || disabled || !text.trim()}>
          {busy ? 'Executando…' : 'Enviar'}
        </button>
      </div>
    </form>
  )
}
