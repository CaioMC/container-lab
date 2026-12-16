import type { FileItem } from '../domain/conversationReducer'
import { bytes } from '../domain/format'

const DELIVERY = { DOWNLOAD: 'download oficial', BASE64: 'via base64 nos logs' }

/** Arquivos gerados no container, já no servidor, com link para baixar. */
export function FileList({ files }: { files: FileItem[] }) {
  return (
    <article className="card files-card">
      <header>
        <span className="icon" aria-hidden>
          ⇩
        </span>
        <strong>Arquivos gerados</strong>
      </header>
      <ul>
        {files.map((file) => (
          <li key={file.fileId}>
            {file.failed ? (
              <span className="danger">
                {file.filename}: {file.failed}
              </span>
            ) : (
              <>
                <a href={file.url} download={file.filename}>
                  {file.filename}
                </a>
                <span className="muted small">
                  {' '}
                  {bytes(file.bytes ?? 0)} · {file.delivery ? DELIVERY[file.delivery] : ''} · {file.seconds?.toFixed(1)} s
                </span>
              </>
            )}
          </li>
        ))}
      </ul>
    </article>
  )
}
