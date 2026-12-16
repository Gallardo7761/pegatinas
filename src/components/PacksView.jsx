import { Download, ImageOff, MessageCircle, Package, PencilLine, Trash2 } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { bouncy, soft } from '../motion'
import { api, PACK_MIN } from '../api'
import { useAuth } from '../auth'
import { usePaginated } from '../usePaginated'
import { LoadMore } from './LoadMore'
import { packKind } from './PackTray'
import { Avatar, StickerArt } from './Sticker'

const PAGE_SIZE = 12

const ANDROID = /Android/i.test(navigator.userAgent)
const APK_URL = 'https://cdn.killobyte.es/files/pegatinas/pegatinas.apk'
const importUrl = (id) =>
  `intent://importar?pack=${id}#Intent;scheme=pegatinas;package=es.killobyte.pegatinas;` +
  `S.browser_fallback_url=${encodeURIComponent(APK_URL)};end`

const fmtDate = (iso) => new Date(iso).toLocaleDateString('es-ES', { day: 'numeric', month: 'short' })

// Siempre 8 huecos (4×2) para que todas las tarjetas midan lo mismo, tenga el pack 3 o 30 stickers
const SLOTS = 8
function previewSlots(items) {
  const overflow = items.length > SLOTS
  const shown = items.slice(0, overflow ? SLOTS - 1 : SLOTS)
  const empty = SLOTS - shown.length - (overflow ? 1 : 0)
  return { shown, more: overflow ? items.length - shown.length : 0, empty }
}

// refreshKey: súbelo para volver a pedir la primera página (p. ej. tras guardar un pack)
export function PacksView({ refreshKey, onDownload, onEdit, onDelete, onGoLibrary }) {
  const { user } = useAuth()
  const list = usePaginated((cursor) => api.listPacks({ cursor, limit: PAGE_SIZE }), [refreshKey])
  const { items: packs, loading } = list

  const remove = async (pack) => {
    if (!(await onDelete(pack))) return
    list.update((s) => ({ items: s.items.filter((p) => p.id !== pack.id), total: s.total == null ? null : s.total - 1 }))
  }

  if (!loading && !packs.length)
    return (
      <div className="empty tall">
        <Package size={44} />
        <h3>{list.error ? 'No se pudieron cargar los packs' : 'Aún no hay packs'}</h3>
        <p className="muted">{list.error ? list.error.message : 'Elige stickers en la biblioteca y guárdalos como pack.'}</p>
        <button className="btn primary" onClick={onGoLibrary}>
          Ir a la biblioteca
        </button>
      </div>
    )

  return (
    <>
      <section className="hero">
        <h1>Packs</h1>
        <p className="muted">
          {ANDROID
            ? 'Pulsa «A WhatsApp» para añadir el pack de una vez (la primera vez te bajará la app de Pegatinas).'
            : 'Descarga el .wastickers o abre esta página en el móvil para añadirlo a WhatsApp de una vez.'}
        </p>
      </section>
      <div className="packs">
        {loading && !packs.length && Array.from({ length: 3 }, (_, i) => <div key={i} className="pack skeleton" />)}
        <AnimatePresence mode="popLayout">
          {packs.map((p, i) => {
              // El servidor manda los stickers del pack; uno borrado de la biblioteca ya no viene
              const items = p.stickers ?? []
              const missing = p.stickerIds.length - items.length
              const tray = items.find((s) => s.id === p.trayStickerId) ?? items[0]
              const delay = (i % PAGE_SIZE) * 0.06
              const { shown, more, empty } = previewSlots(items)
              const broken = items.length < PACK_MIN
              return (
                <motion.article
                  key={p.id}
                  layout
                  className="pack"
                  initial={{ opacity: 0, y: 24 }}
                  animate={{ opacity: 1, y: 0, transition: { ...soft, delay } }}
                  exit={{ opacity: 0, scale: 0.9 }}
                  whileHover={{ y: -4, transition: bouncy }}
                >
                  <div className="pack-preview">
                    {shown.map((s, j) => (
                      <motion.div
                        key={s.id}
                        className="pp"
                        initial={{ scale: 0, rotate: -15 }}
                        animate={{ scale: 1, rotate: 0 }}
                        transition={{ ...bouncy, delay: delay + j * 0.03 }}
                      >
                        <StickerArt sticker={s} />
                      </motion.div>
                    ))}
                    {more > 0 && <div className="pp more">+{more}</div>}
                    {Array.from({ length: empty }, (_, k) => (
                      <div key={`e${k}`} className="pp slot" />
                    ))}
                  </div>
                  <div className="pack-body">
                    <div className="pack-title">
                      <div className="tray-icon sm">{tray ? <StickerArt sticker={tray} /> : <ImageOff size={20} />}</div>
                      <div>
                        <h3 title={p.name}>{p.name}</h3>
                        {missing > 0 ? (
                          <span className="warn-text small">
                            {missing} sticker{missing === 1 ? '' : 's'} ya no existe{missing === 1 ? '' : 'n'} · quedan {items.length}
                          </span>
                        ) : (
                          <span className="muted small">
                            {items.length} stickers · {packKind(items)} · {p.downloads} descargas
                          </span>
                        )}
                      </div>
                    </div>
                    <div className="pack-foot">
                      <span className="by">
                        <Avatar person={p.createdBy} size={22} /> <span className="muted small">{fmtDate(p.createdAt)}</span>
                      </span>
                      <div className="pack-actions">
                        {user && user.id === p.createdBy?.id && (
                          <button className="icon-btn" onClick={() => remove(p)} title="Borrar pack" aria-label="Borrar pack">
                            <Trash2 size={18} />
                          </button>
                        )}
                        <button className="icon-btn" onClick={() => onEdit(p)} title="Usar como base" aria-label="Usar como base">
                          <PencilLine size={18} />
                        </button>
                        {ANDROID ? (
                          <>
                            <button className="icon-btn" onClick={() => onDownload(p)} disabled={broken} title="Descargar .wastickers" aria-label="Descargar .wastickers">
                              <Download size={18} />
                            </button>
                            {broken ? (
                              <button className="btn primary sm" disabled title={`WhatsApp necesita al menos ${PACK_MIN} stickers`}>
                                <MessageCircle size={16} /> A WhatsApp
                              </button>
                            ) : (
                              <a className="btn primary sm" href={importUrl(p.id)}>
                                <MessageCircle size={16} /> A WhatsApp
                              </a>
                            )}
                          </>
                        ) : (
                          <button
                            className="btn primary sm"
                            onClick={() => onDownload(p)}
                            disabled={broken}
                            title={broken ? `WhatsApp necesita al menos ${PACK_MIN} stickers` : undefined}
                          >
                            <Download size={16} /> Descargar
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                </motion.article>
              )
            })}
        </AnimatePresence>
      </div>
      <LoadMore
        hasMore={list.hasMore}
        loading={list.loadingMore}
        error={list.error}
        onLoadMore={list.loadMore}
        count={packs.length}
        total={list.total}
        noun="packs"
      />
    </>
  )
}
