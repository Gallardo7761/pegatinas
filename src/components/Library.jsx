import { useEffect, useState } from 'react'
import { ImagePlus, Search, SearchX } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { api } from '../api'
import { spring } from '../motion'
import { usePaginated } from '../usePaginated'
import { LoadMore } from './LoadMore'
import { Avatar, StickerCard } from './Sticker'

const TYPES = [
  ['all', 'Todos'],
  ['static', 'Estáticos'],
  ['animated', 'Animados'],
]
const PAGE_SIZE = 24

function useDebounced(value, ms = 250) {
  const [v, setV] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setV(value), ms)
    return () => clearTimeout(t)
  }, [value, ms])
  return v
}

// refreshKey: súbelo para volver a la primera página (p. ej. tras subir stickers)
export function Library({ selection, onToggle, onSeen, onUpload, refreshKey }) {
  const [q, setQ] = useState('')
  const [type, setType] = useState('all')
  const [tag, setTag] = useState(null)
  const [owner, setOwner] = useState(null)
  const [sort, setSort] = useState('recent')
  const [facets, setFacets] = useState({ tags: [], uploaders: [] })
  const dq = useDebounced(q.trim())

  const list = usePaginated(
    (cursor) => api.listStickers({ q: dq, type, tag, uploader: owner, sort, cursor, limit: PAGE_SIZE }),
    [dq, type, tag, owner, sort, refreshKey],
  )

  useEffect(() => {
    api.stickerFacets().then(setFacets).catch(() => {})
  }, [refreshKey])

  // App guarda los stickers vistos para poder mostrar la selección aunque cambien los filtros
  useEffect(() => {
    onSeen(list.items)
  }, [list.items, onSeen])

  const reset = () => (setQ(''), setType('all'), setTag(null), setOwner(null))
  const filtered = Boolean(dq || type !== 'all' || tag || owner)
  const firstLoad = list.loading && !list.items.length

  return (
    <>
      <section className="hero">
        <h1>
          La biblioteca de stickers <span className="grad">del grupo</span>
        </h1>
        <p className="muted">Toca stickers para meterlos en un pack y descárgalo listo para WhatsApp.</p>
      </section>

      <section className="toolbar">
        <label className="search">
          <Search size={18} />
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Busca por nombre, etiqueta o emoji…" />
        </label>
        <div className="segmented" role="tablist">
          {TYPES.map(([v, label]) => (
            <button key={v} className={type === v ? 'on' : ''} onClick={() => setType(v)} role="tab" aria-selected={type === v}>
              {type === v && <motion.span layoutId="segmented-pill" className="pill" transition={spring} />}
              {label}
            </button>
          ))}
        </div>
        <select className="select" value={sort} onChange={(e) => setSort(e.target.value)} aria-label="Ordenar">
          <option value="recent">Recientes</option>
          <option value="popular">Más usados</option>
        </select>
      </section>

      <section className="filters">
        <div className="chips">
          {facets.tags.map(({ tag: t, count }) => (
            <button key={t} className={`chip ${tag === t ? 'on' : ''}`} onClick={() => setTag(tag === t ? null : t)}>
              #{t} <span>{count}</span>
            </button>
          ))}
        </div>
        <div className="people">
          {facets.uploaders.map((u) => (
            <button
              key={u.id}
              className={`person ${owner === u.id ? 'on' : ''} ${owner && owner !== u.id ? 'dim' : ''}`}
              onClick={() => setOwner(owner === u.id ? null : u.id)}
              title={`Subidos por ${u.name}`}
            >
              <Avatar person={u} size={32} />
            </button>
          ))}
        </div>
      </section>

      <div className={`grid ${list.loading && !firstLoad ? 'refreshing' : ''}`} aria-busy={list.loading}>
        {firstLoad ? (
          Array.from({ length: 18 }, (_, i) => <div key={i} className="card skeleton" />)
        ) : (
          <AnimatePresence mode="popLayout" initial={false}>
            {list.items.map((s) => (
              <StickerCard key={s.id} sticker={s} index={selection.indexOf(s.id)} onToggle={onToggle} />
            ))}
          </AnimatePresence>
        )}
      </div>

      <LoadMore
        hasMore={list.hasMore}
        loading={list.loadingMore}
        error={list.error}
        onLoadMore={list.loadMore}
        count={list.items.length}
        total={list.total}
        noun="stickers"
      />

      {!list.loading && !list.items.length && (
        <motion.div className="empty" initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }}>
          {filtered || list.error ? <SearchX size={40} /> : <ImagePlus size={40} />}
          <p>
            {list.error
              ? 'No se pudo cargar la biblioteca.'
              : filtered
                ? 'Nada por aquí con esos filtros.'
                : 'La biblioteca está vacía: sube los primeros stickers.'}
          </p>
          {filtered ? (
            <button className="btn ghost" onClick={reset}>
              Quitar filtros
            </button>
          ) : (
            !list.error &&
            onUpload && (
              <button className="btn primary" onClick={onUpload}>
                Subir stickers
              </button>
            )
          )}
        </motion.div>
      )}
    </>
  )
}
