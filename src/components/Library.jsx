import { useEffect, useState } from 'react'
import { Check, ImagePlus, Search, SearchX, Settings2, Trash2 } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { api } from '../api'
import { useAuth } from '../auth'
import { spring } from '../motion'
import { usePaginated } from '../usePaginated'
import { refreshTags } from '../useTags'
import { EditDialog } from './EditDialog'
import { LoadMore } from './LoadMore'
import { Avatar, StickerCard } from './Sticker'
import { useToast } from './Toast'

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

// refreshKey: súbelo para volver a la primera página
export function Library({ selection, onToggle, onSeen, onUpload, refreshKey, managing, onManage, onDeleted }) {
  const { user } = useAuth()
  const notify = useToast()
  const [editing, setEditing] = useState(null)
  const [marked, setMarked] = useState(() => new Set())
  const [facetsKey, setFacetsKey] = useState(0)
  const [deleting, setDeleting] = useState(false)
  const [q, setQ] = useState('')
  const [type, setType] = useState('all')
  const [tag, setTag] = useState(null)
  const [owner, setOwner] = useState(null)
  const [sort, setSort] = useState('recent')
  const [facets, setFacets] = useState({ tags: [], uploaders: [] })
  const dq = useDebounced(q.trim())
  const uploader = managing ? user?.id : owner

  const list = usePaginated(
    (cursor) => api.listStickers({ q: dq, type, tag, uploader, sort, cursor, limit: PAGE_SIZE }),
    [dq, type, tag, uploader, sort, refreshKey],
  )

  useEffect(() => {
    api.stickerFacets().then(setFacets).catch(() => {})
  }, [refreshKey, facetsKey])

  useEffect(() => {
    if (managing && !user) onManage(false)
  }, [managing, user, onManage])
  useEffect(() => {
    if (!managing) setMarked(new Set())
  }, [managing])

  const mark = (id) =>
    setMarked((m) => {
      const next = new Set(m)
      next.has(id) ? next.delete(id) : next.add(id)
      return next
    })
  const allMarked = list.items.length > 0 && list.items.every((s) => marked.has(s.id))
  const markAll = () => setMarked(allMarked ? new Set() : new Set(list.items.map((s) => s.id)))

  const changed = () => {
    setFacetsKey((k) => k + 1)
    refreshTags()
  }
  const saved = (sticker) => {
    list.update((st) => ({ items: st.items.map((s) => (s.id === sticker.id ? sticker : s)) }))
    changed()
  }
  const removed = (ids) => {
    const gone = new Set(ids)
    list.update((st) => ({ items: st.items.filter((s) => !gone.has(s.id)), total: st.total == null ? null : st.total - gone.size }))
    setMarked((m) => new Set([...m].filter((id) => !gone.has(id))))
    onDeleted(ids)
    changed()
  }

  const deleteMarked = async () => {
    const ids = [...marked]
    if (!confirm(`¿Borrar ${ids.length} sticker${ids.length === 1 ? '' : 's'}? Desaparecen de la biblioteca y de los packs en los que estén.`))
      return
    setDeleting(true)
    try {
      const { deleted } = await api.deleteStickers(ids)
      removed(deleted)
      notify(
        deleted.length === ids.length
          ? `${deleted.length} sticker${deleted.length === 1 ? '' : 's'} borrado${deleted.length === 1 ? '' : 's'}`
          : `Se borraron ${deleted.length} de ${ids.length}; el resto no era tuyo o ya no existía`,
        deleted.length === ids.length ? 'ok' : 'warn',
      )
    } catch (e) {
      notify(`No se pudo borrar: ${e.message}`, 'warn')
    } finally {
      setDeleting(false)
    }
  }

  useEffect(() => {
    onSeen(list.items)
  }, [list.items, onSeen])

  const reset = () => (setQ(''), setType('all'), setTag(null), setOwner(null))
  const filtered = Boolean(dq || type !== 'all' || tag || (owner && !managing))
  const firstLoad = list.loading && !list.items.length

  return (
    <>
      <section className="hero">
        {managing ? (
          <>
            <h1>
              Tus <span className="grad">stickers</span>
            </h1>
            <p className="muted">Marca los que quieras borrar, o usa el lápiz para cambiarles el nombre, las etiquetas o la imagen.</p>
          </>
        ) : (
          <>
            <h1>
              La biblioteca de stickers <span className="grad">del grupo</span>
            </h1>
            <p className="muted">Toca stickers para meterlos en un pack y descárgalo listo para WhatsApp.</p>
          </>
        )}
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
        {user && (
          <button className={`btn ${managing ? 'primary' : 'ghost'} manage-btn`} onClick={() => onManage(!managing)} aria-pressed={managing}>
            {managing ? <Check size={18} /> : <Settings2 size={18} />}
            <span className="hide-sm">{managing ? 'Hecho' : 'Gestionar mis stickers'}</span>
          </button>
        )}
      </section>

      <section className="filters">
        <div className="chips">
          {facets.tags.map(({ tag: t, count }) => (
            <button key={t} className={`chip ${tag === t ? 'on' : ''}`} onClick={() => setTag(tag === t ? null : t)}>
              #{t} <span>{count}</span>
            </button>
          ))}
        </div>
        <div className={`people ${managing ? 'locked' : ''}`}>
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
              <StickerCard
                key={s.id}
                sticker={s}
                index={selection.indexOf(s.id)}
                onToggle={managing ? mark : onToggle}
                managing={managing}
                checked={marked.has(s.id)}
                onEdit={user && s.uploader?.id === user.id ? setEditing : undefined}
              />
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
                : managing
                  ? 'Aún no has subido ningún sticker.'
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

      <AnimatePresence>
        {managing && (
          <motion.div
            className="tray manage-bar"
            role="region"
            aria-label="Borrado en lote"
            initial={{ y: 120, opacity: 0 }}
            animate={{ y: 0, opacity: 1 }}
            exit={{ y: 120, opacity: 0 }}
            transition={spring}
          >
            <div className="tray-info">
              <strong>
                <motion.span key={marked.size} className="tray-count" initial={{ y: -8, opacity: 0 }} animate={{ y: 0, opacity: 1 }}>
                  {marked.size}
                </motion.span>{' '}
                <span className="muted">marcado{marked.size === 1 ? '' : 's'}</span>
              </strong>
              <span className="muted">Toca tus stickers para marcarlos</span>
            </div>
            <button className="btn ghost sm" onClick={markAll} disabled={!list.items.length}>
              {allMarked ? 'Ninguno' : 'Todos'}
            </button>
            <button className="btn danger" onClick={deleteMarked} disabled={!marked.size || deleting}>
              <Trash2 size={18} /> {deleting ? 'Borrando…' : <>Borrar<span className="hide-sm"> {marked.size || ''}</span></>}
            </button>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {editing && (
          <EditDialog key={editing.id} sticker={editing} onClose={() => setEditing(null)} onSaved={saved} onDeleted={removed} />
        )}
      </AnimatePresence>
    </>
  )
}
