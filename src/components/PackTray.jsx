import { ArrowRight, Trash2 } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { bouncy, spring } from '../motion'
import { PACK_MAX, PACK_MIN } from '../api'
import { StickerArt } from './Sticker'

export function packIssues(items) {
  const animated = items.filter((s) => s.animated).length
  return {
    tooFew: items.length < PACK_MIN,
    tooMany: items.length > PACK_MAX,
    mixed: animated > 0 && animated < items.length,
    animated: animated > 0 && animated === items.length,
  }
}

export function PackTray({ items, onClear, onOpen }) {
  return <AnimatePresence>{items.length > 0 && <Tray items={items} onClear={onClear} onOpen={onOpen} />}</AnimatePresence>
}

function Tray({ items, onClear, onOpen }) {
  const { tooFew, mixed } = packIssues(items)
  const hint = tooFew
    ? `Añade ${PACK_MIN - items.length} más como mínimo`
    : mixed
      ? 'Mezclas animados y estáticos'
      : 'Listo para empaquetar'

  return (
    <motion.div
      className="tray"
      role="region"
      aria-label="Pack en construcción"
      initial={{ y: 120, opacity: 0 }}
      animate={{ y: 0, opacity: 1 }}
      exit={{ y: 120, opacity: 0 }}
      transition={spring}
    >
      <div className="tray-thumbs">
        <AnimatePresence mode="popLayout" initial={false}>
          {items.slice(-5).map((s) => (
            <motion.div
              key={s.id}
              layout
              className="thumb"
              initial={{ scale: 0, rotate: -20 }}
              animate={{ scale: 1, rotate: 0 }}
              exit={{ scale: 0, opacity: 0 }}
              transition={bouncy}
            >
              <StickerArt sticker={s} />
            </motion.div>
          ))}
        </AnimatePresence>
      </div>
      <div className="tray-info">
        <strong>
          <motion.span key={items.length} className="tray-count" initial={{ y: -8, opacity: 0 }} animate={{ y: 0, opacity: 1 }} transition={bouncy}>
            {items.length}
          </motion.span>
          <span className="muted">/{PACK_MAX}</span>
        </strong>
        <span className={tooFew || mixed ? 'warn-text' : 'ok-text'}>{hint}</span>
      </div>
      <button className="icon-btn" onClick={onClear} aria-label="Vaciar selección" title="Vaciar">
        <Trash2 size={18} />
      </button>
      <button className="btn primary" onClick={onOpen}>
        Crear pack <ArrowRight size={18} />
      </button>
    </motion.div>
  )
}
