import { useEffect, useState } from 'react'
import { Check, Download, KeyRound, Save, Star, X } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { bouncy, spring } from '../motion'
import { PACK_MAX, PACK_MIN } from '../api'
import { useAuth } from '../auth'
import { Modal } from './Modal'
import { packIssues } from './PackTray'
import { StickerArt } from './Sticker'

export function PackDialog({ items, onClose, onRemove, onSave, onDownload }) {
  const { user, login } = useAuth()
  const [name, setName] = useState('')
  const [publisher, setPublisher] = useState(user?.name ?? '')
  const [trayId, setTrayId] = useState(items[0]?.id)
  const [busy, setBusy] = useState(null)

  useEffect(() => {
    if (user) setPublisher((p) => p || user.name)
  }, [user])

  const tray = items.find((s) => s.id === trayId) ?? items[0]
  const { tooFew, tooMany, kind } = packIssues(items)
  const checks = [
    { ok: !tooFew && !tooMany, label: `Entre ${PACK_MIN} y ${PACK_MAX} stickers (${items.length})` },
    { ok: name.trim().length > 0 && name.length <= 128, label: 'El pack tiene nombre' },
  ]
  const valid = checks.every((c) => c.ok)
  const draft = {
    name: name.trim(),
    publisher: publisher.trim() || 'Pegatinas',
    trayStickerId: tray?.id,
    stickerIds: items.map((s) => s.id),
  }

  const run = (kind, fn) => async () => {
    setBusy(kind)
    try {
      await fn(draft)
    } finally {
      setBusy(null)
    }
  }

  return (
    <Modal
      wide
      title="Nuevo pack"
      subtitle="Se convierte a WebP 512×512 con icono 96×96 al descargar."
      onClose={onClose}
      footer={
        <>
          <button className="btn ghost" disabled={!valid || busy} onClick={run('dl', onDownload)}>
            <Download size={18} /> {busy === 'dl' ? 'Preparando…' : 'Descargar .wastickers'}
          </button>
          {user ? (
            <button className="btn primary" disabled={!valid || busy} onClick={run('save', onSave)}>
              <Save size={18} /> {busy === 'save' ? 'Guardando…' : 'Guardar en la biblioteca'}
            </button>
          ) : (
            <button className="btn primary" onClick={login}>
              <KeyRound size={18} /> Entra para guardarlo
            </button>
          )}
        </>
      }
    >
      <div className="pack-form">
        <div className="pack-side">
          <div className="tray-preview">
            <div className="tray-icon">{tray && <StickerArt sticker={tray} />}</div>
            <div>
              <strong>{name || 'Nombre del pack'}</strong>
              <span className="muted">
                {publisher || 'Pegatinas'} · {items.length} stickers · {kind}
              </span>
            </div>
          </div>
          <label className="field">
            <span>Nombre</span>
            <input value={name} maxLength={128} onChange={(e) => setName(e.target.value)} placeholder="Ej. Clásicos del grupo" autoFocus />
          </label>
          <label className="field">
            <span>Autor</span>
            <input value={publisher} maxLength={128} onChange={(e) => setPublisher(e.target.value)} placeholder="Pegatinas" />
          </label>
          <ul className="checks">
            {checks.map((c) => (
              <li key={c.label} className={c.ok ? 'ok' : ''}>
                <span className="dot">
                  <AnimatePresence>
                    {c.ok && (
                      <motion.span initial={{ scale: 0 }} animate={{ scale: 1 }} exit={{ scale: 0 }} transition={bouncy} style={{ display: 'grid' }}>
                        <Check size={14} strokeWidth={3} />
                      </motion.span>
                    )}
                  </AnimatePresence>
                </span>
                {c.label}
              </li>
            ))}
          </ul>
          {kind === 'mixto' && (
            <p className="muted small">WhatsApp no mezcla tipos: los estáticos irán como animados que no se mueven.</p>
          )}
        </div>

        <div>
          <p className="muted small">Pulsa la ★ para elegir el icono del pack.</p>
          <div className="pack-grid">
            <AnimatePresence mode="popLayout" initial={false}>
            {items.map((s) => (
              <motion.div
                key={s.id}
                layout
                className={`mini ${s.id === tray?.id ? 'is-tray' : ''}`}
                exit={{ scale: 0.5, opacity: 0 }}
                transition={spring}
              >
                <StickerArt sticker={s} />
                <button className="mini-star" onClick={() => setTrayId(s.id)} aria-label="Usar como icono">
                  <Star size={14} fill={s.id === tray?.id ? 'currentColor' : 'none'} />
                </button>
                <button className="mini-x" onClick={() => onRemove(s.id)} aria-label="Quitar">
                  <X size={14} />
                </button>
              </motion.div>
            ))}
            </AnimatePresence>
          </div>
        </div>
      </div>
    </Modal>
  )
}
