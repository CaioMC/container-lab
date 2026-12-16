import { Fragment } from 'react'

const LINK = /\[([^\]]+)\]\(([^)\s]+)\)/g

/** Texto do modelo com links markdown `[nome](url)`; o resto fica como texto puro. */
export function MessageText({ text }: { text: string }) {
  const parts: React.ReactNode[] = []
  let last = 0

  for (const match of text.matchAll(LINK)) {
    parts.push(<Fragment key={`t${last}`}>{text.slice(last, match.index)}</Fragment>)

    const url = match[2]!
    const safe = url.startsWith('/api/files/')

    parts.push(
      safe ? (
        <a key={`a${match.index}`} href={url} download>
          {match[1]}
        </a>
      ) : (
        <span key={`s${match.index}`} className="muted" title={url}>
          {match[1]}
        </span>
      ),
    )
    last = (match.index ?? 0) + match[0].length
  }

  parts.push(<Fragment key="end">{text.slice(last)}</Fragment>)

  return <p className="message-text">{parts}</p>
}
