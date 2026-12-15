import { Check, Pencil, Plus } from 'lucide-react'
import { motion } from 'motion/react'
import { bouncy, popIn, spring } from '../motion'

export function StickerArt({ sticker }) {
  if (sticker.url) {
    return sticker.mime?.startsWith('video/') ? (
      <video className="sticker-media" src={sticker.url} autoPlay loop muted playsInline />
    ) : (
      <img className="sticker-media" src={sticker.url} alt={sticker.name} loading="lazy" draggable={false} />
    )
  }
  const delay = `${(parseInt(sticker.id.replace(/\D/g, ''), 10) % 7) * -0.3}s`
  return (
    <span className={`sticker-emoji ${sticker.animated ? 'wiggle' : ''}`} style={{ animationDelay: delay }} aria-hidden>
      {sticker.emoji}
    </span>
  )
}

export function Avatar({ person, size = 28 }) {
  if (!person) return null
  return (
    <span className="avatar" style={{ '--c': person.color, '--size': `${size}px` }} title={person.name}>
      {person.name[0]}
    </span>
  )
}

export function StickerCard({ sticker, index, onToggle, onEdit, managing, checked, ref }) {
  const selected = managing ? checked : index >= 0
  const tilt = parseInt(sticker.id.replace(/\D/g, ''), 10) % 2 ? 1.5 : -1.5
  return (
    <motion.div ref={ref} layout {...popIn} transition={spring} whileHover={{ y: -4, rotate: tilt, transition: bouncy }} className="card-wrap">
      <motion.button
        whileTap={{ scale: 0.93 }}
        className={`card ${selected ? 'selected' : ''} ${managing ? 'managing' : ''}`}
        onClick={() => onToggle(sticker.id)}
        aria-pressed={selected}
        title={`${sticker.name} · ${sticker.tags.map((t) => '#' + t).join(' ')}`}
      >
        <div className="art">
          <StickerArt sticker={sticker} />
        </div>
        <div className="card-meta">
          <span className="card-name">{sticker.name}</span>
          <Avatar person={sticker.uploader} size={20} />
        </div>
        <span className={`format ${sticker.animated ? 'anim' : ''}`}>{sticker.format}</span>
        <span className="pick">
          {managing ? (
            selected && <Check size={16} strokeWidth={3} />
          ) : selected ? (
            <motion.b key={index} initial={{ scale: 0.2 }} animate={{ scale: 1 }} transition={bouncy}>
              {index + 1}
            </motion.b>
          ) : (
            <Plus size={16} strokeWidth={3} />
          )}
        </span>
      </motion.button>
      {onEdit && (
        <button className="card-edit" onClick={() => onEdit(sticker)} title="Editar" aria-label={`Editar ${sticker.name}`}>
          <Pencil size={14} strokeWidth={2.5} />
        </button>
      )}
    </motion.div>
  )
}
