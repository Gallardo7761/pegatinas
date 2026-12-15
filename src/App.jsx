import { useCallback, useEffect, useMemo, useState } from 'react'
import { AnimatePresence, motion } from 'motion/react'
import { api, PACK_MAX, USE_MOCK } from './api'
import { Header } from './components/Header'
import { Library } from './components/Library'
import { PackDialog } from './components/PackDialog'
import { PacksView } from './components/PacksView'
import { PackTray } from './components/PackTray'
import { useToast } from './components/Toast'
import { UploadDialog } from './components/UploadDialog'
import { refreshTags } from './useTags'

export default function App() {
  const notify = useToast()
  const [view, setView] = useState('library')
  // Stickers vistos en cualquier página: la selección del pack sobrevive a filtros y paginación
  const [known, setKnown] = useState(() => new Map())
  const [selection, setSelection] = useState([])
  const [packTotal, setPackTotal] = useState(null)
  const [libraryKey, setLibraryKey] = useState(0)
  const [packsKey, setPacksKey] = useState(0)
  const [modal, setModal] = useState(null) // 'upload' | 'pack' | null
  const [managing, setManaging] = useState(false)

  useEffect(() => {
    api
      .listPacks({ limit: 1 })
      .then((r) => setPackTotal(r.total ?? null))
      .catch(() => {})
  }, [])

  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [view])

  // El backend vuelve con ?login=error si el SSO falla
  useEffect(() => {
    const url = new URL(location.href)
    if (url.searchParams.get('login') !== 'error') return
    notify('No se pudo iniciar sesión con el SSO', 'warn')
    url.searchParams.delete('login')
    history.replaceState(null, '', url)
  }, [notify])

  const remember = useCallback((list) => {
    if (!list?.length) return
    setKnown((prev) => {
      if (list.every((s) => prev.get(s.id) === s)) return prev
      const next = new Map(prev)
      list.forEach((s) => next.set(s.id, s))
      return next
    })
  }, [])

  const selected = useMemo(() => selection.map((id) => known.get(id)).filter(Boolean), [selection, known])

  const toggle = (id) => {
    if (!selection.includes(id) && selection.length >= PACK_MAX)
      return notify(`Un pack admite como mucho ${PACK_MAX} stickers`, 'warn')
    setSelection((sel) => (sel.includes(id) ? sel.filter((x) => x !== id) : [...sel, id]))
  }

  const closeModal = useCallback(() => setModal(null), [])

  const download = async (pack) => {
    try {
      const res = await api.downloadPack(pack)
      notify(res?.simulated ? `«${pack.name}» descargado (simulado)` : 'Descarga iniciada', 'ok')
    } catch (e) {
      notify(`Error al descargar: ${e.message}`, 'warn')
    }
  }

  const savePack = async (draft) => {
    const pack = await api.createPack(draft)
    setSelection([])
    setModal(null)
    setPackTotal((t) => (t == null ? t : t + 1))
    setPacksKey((k) => k + 1)
    setView('packs')
    notify(`Pack «${pack.name}» guardado`, 'ok')
  }

  const upload = async (items) => {
    const created = await api.uploadStickers(items)
    remember(created)
    return created
  }

  const uploaded = (count) => {
    refreshTags()
    setLibraryKey((k) => k + 1)
    setView('library')
    notify(`${count} sticker${count === 1 ? '' : 's'} subido${count === 1 ? '' : 's'}`, 'ok')
  }

  const stickersDeleted = useCallback((ids) => {
    const gone = new Set(ids)
    setSelection((sel) => (sel.some((id) => gone.has(id)) ? sel.filter((id) => !gone.has(id)) : sel))
  }, [])

  // true si se borró
  const deletePack = async (pack) => {
    if (!confirm(`¿Borrar el pack «${pack.name}»? Los stickers se quedan en la biblioteca.`)) return false
    try {
      await api.deletePack(pack.id)
    } catch (e) {
      notify(`No se pudo borrar: ${e.message}`, 'warn')
      return false
    }
    setPackTotal((t) => (t == null ? t : t - 1))
    notify('Pack borrado')
    return true
  }

  const editPack = (pack) => {
    const stickers = pack.stickers ?? []
    remember(stickers)
    setSelection(stickers.map((s) => s.id))
    setManaging(false)
    setView('library')
    notify('Stickers cargados en el creador de packs')
  }

  const changeView = (v) => {
    setManaging(false)
    setView(v)
  }

  return (
    <div className={`shell ${selected.length || managing ? 'with-tray' : ''}`}>
      <Header view={view} onView={changeView} packCount={packTotal} onUpload={() => setModal('upload')} />

      <main className="main">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div
            key={view}
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -8 }}
            transition={{ duration: 0.18, ease: 'easeOut' }}
          >
            {view === 'library' ? (
              <Library
                selection={selection}
                onToggle={toggle}
                onSeen={remember}
                onUpload={() => setModal('upload')}
                refreshKey={libraryKey}
                managing={managing}
                onManage={setManaging}
                onDeleted={stickersDeleted}
              />
            ) : (
              <PacksView
                refreshKey={packsKey}
                onDownload={download}
                onEdit={editPack}
                onDelete={deletePack}
                onGoLibrary={() => setView('library')}
              />
            )}
          </motion.div>
        </AnimatePresence>
      </main>

      {/* Footer común de killobyte: lo define kb.js (CDN del tema, cargado en index.html) */}
      <kb-footer />

      {USE_MOCK && <div className="mock-badge">Datos simulados</div>}

      <PackTray items={managing ? [] : selected} onClear={() => setSelection([])} onOpen={() => setModal('pack')} />

      <AnimatePresence>
        {modal === 'pack' && selected.length > 0 && (
          <PackDialog key="pack" items={selected} onClose={closeModal} onRemove={toggle} onSave={savePack} onDownload={download} />
        )}
        {modal === 'upload' && <UploadDialog key="upload" onClose={closeModal} onUpload={upload} onUploaded={uploaded} />}
      </AnimatePresence>
    </div>
  )
}
