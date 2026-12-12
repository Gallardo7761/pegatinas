import { useEffect, useRef, useState } from 'react'
import { ImagePlus, KeyRound, Lock, Trash2, UploadCloud } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { spring } from '../motion'
import { useAuth } from '../auth'
import { Modal } from './Modal'
import { useToast } from './Toast'

const ACCEPT = 'image/webp,image/png,image/gif,image/jpeg,video/webm,video/mp4'
const MAX_MB = 8
// Cloudflare (plan gratuito) corta peticiones de más de 100 MB y respuestas que tarden más de 100 s:
// se sube en tandas pequeñas para no rozar ninguno de los dos
const BATCH_FILES = 8
const BATCH_BYTES = 80 * 1024 * 1024
function toBatches(list) {
  const out = []
  let cur = []
  let bytes = 0
  for (const f of list) {
    if (cur.length && (cur.length >= BATCH_FILES || bytes + f.file.size > BATCH_BYTES)) {
      out.push(cur)
      cur = []
      bytes = 0
    }
    cur.push(f)
    bytes += f.file.size
  }
  if (cur.length) out.push(cur)
  return out
}
const isAnimated = (f) => f.type === 'image/gif' || f.type.startsWith('video/')
const splitList = (s) => s.split(',').map((t) => t.trim().toLowerCase().replace(/^#/, '')).filter(Boolean)
const splitEmojis = (s) => [...new Intl.Segmenter().segment(s.replace(/\s/g, ''))].map((x) => x.segment).slice(0, 3)

export function UploadDialog({ onClose, onUpload, onUploaded }) {
  const { user, login, loading } = useAuth()
  const notify = useToast()
  const [progress, setProgress] = useState(null) // { done, total } mientras sube
  const [files, setFiles] = useState([])
  const [sharedTags, setSharedTags] = useState('')
  const [drag, setDrag] = useState(false)
  const [busy, setBusy] = useState(false)
  const input = useRef(null)
  const uploaded = useRef(false)

  const filesRef = useRef(files)
  filesRef.current = files
  useEffect(() => () => !uploaded.current && filesRef.current.forEach((f) => URL.revokeObjectURL(f.previewUrl)), [])

  const add = (list) => {
    const next = [...list]
      .filter((f) => ACCEPT.includes(f.type))
      .map((file) => ({
        id: crypto.randomUUID(),
        file,
        previewUrl: URL.createObjectURL(file),
        name: file.name.replace(/\.[^.]+$/, '').replace(/[-_]+/g, ' '),
        emojis: '',
        tags: '',
        animated: isAnimated(file),
        tooBig: file.size > MAX_MB * 1024 * 1024,
      }))
    setFiles((f) => [...f, ...next])
  }
  const patch = (id, p) => setFiles((fs) => fs.map((f) => (f.id === id ? { ...f, ...p } : f)))
  const remove = (id) =>
    setFiles((fs) => {
      const f = fs.find((x) => x.id === id)
      f && URL.revokeObjectURL(f.previewUrl)
      return fs.filter((x) => x.id !== id)
    })

  const ready = files.filter((f) => !f.tooBig)
  const toItem = (f) => ({
    file: f.file,
    previewUrl: f.previewUrl,
    name: f.name.trim(),
    emojis: splitEmojis(f.emojis),
    tags: [...new Set([...splitList(f.tags), ...splitList(sharedTags)])],
    animated: f.animated,
  })

  // Tanda a tanda; las que se suben salen de la lista, así un reintento no duplica nada
  const submit = async () => {
    const total = ready.length
    let done = 0
    setBusy(true)
    try {
      for (const batch of toBatches(ready)) {
        setProgress({ done, total })
        await onUpload(batch.map(toItem))
        done += batch.length
        const ids = new Set(batch.map((f) => f.id))
        setFiles((fs) => fs.filter((f) => !ids.has(f.id)))
      }
      uploaded.current = true
      onUploaded(done)
      onClose()
    } catch (e) {
      if (done) onUploaded(done)
      notify(done ? `Se subieron ${done} de ${total}; el resto falló: ${e.message}` : `No se pudo subir: ${e.message}`, 'warn')
    } finally {
      setBusy(false)
      setProgress(null)
    }
  }

  if (!user)
    return (
      <Modal title="Subir stickers" onClose={onClose}>
        <div className="gate">
          <motion.div
            className="gate-icon"
            initial={{ scale: 0, rotate: -40 }}
            animate={{ scale: 1, rotate: -6 }}
            transition={{ type: 'spring', stiffness: 400, damping: 14, delay: 0.1 }}
          >
            <Lock size={28} />
          </motion.div>
          <h3>Solo para usuarios registrados</h3>
          <p className="muted">Entra con la misma cuenta que usas en el resto de servicios para poder subir stickers.</p>
          <button className="btn primary lg" onClick={login} disabled={loading}>
            <KeyRound size={18} /> {loading ? 'Conectando…' : 'Entrar con SSO'}
          </button>
        </div>
      </Modal>
    )

  return (
    <Modal
      wide
      title="Subir stickers"
      subtitle="WebP, PNG, GIF, JPG, WebM o MP4. El servidor los recorta y convierte."
      onClose={onClose}
      footer={
        files.length > 0 && (
          <>
            <label className="field inline grow">
              <span>Etiquetas para todos</span>
              <input value={sharedTags} onChange={(e) => setSharedTags(e.target.value)} placeholder="risa, grupo, 2026" />
            </label>
            <button className="btn primary" disabled={!ready.length || busy} onClick={submit}>
              <UploadCloud size={18} /> {busy
                ? progress && progress.total > BATCH_FILES
                  ? `Subiendo ${progress.done}/${progress.total}…`
                  : 'Subiendo…'
                : `Subir ${ready.length}`}
            </button>
          </>
        )
      }
    >
      <div
        className={`dropzone ${drag ? 'drag' : ''} ${files.length ? 'compact' : ''}`}
        onDragOver={(e) => (e.preventDefault(), setDrag(true))}
        onDragLeave={() => setDrag(false)}
        onDrop={(e) => (e.preventDefault(), setDrag(false), add(e.dataTransfer.files))}
        onClick={() => input.current.click()}
      >
        <ImagePlus size={files.length ? 22 : 40} />
        <div>
          <strong>Arrastra aquí tus stickers</strong>
          <span className="muted"> o haz clic para elegirlos</span>
        </div>
        <input ref={input} type="file" multiple accept={ACCEPT} hidden onChange={(e) => (add(e.target.files), (e.target.value = ''))} />
      </div>

      {files.length > 0 && (
        <ul className="upload-list">
          <AnimatePresence initial={false}>
          {files.map((f) => (
            <motion.li
              key={f.id}
              layout
              className={f.tooBig ? 'bad' : ''}
              initial={{ opacity: 0, y: -10, scale: 0.97 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, x: 40, transition: { duration: 0.18 } }}
              transition={spring}
            >
              <div className="upload-thumb">
                {f.file.type.startsWith('video/') ? (
                  <video src={f.previewUrl} autoPlay loop muted playsInline />
                ) : (
                  <img src={f.previewUrl} alt="" />
                )}
                {f.animated && <span className="format anim">anim</span>}
              </div>
              <div className="upload-fields">
                <input className="input" value={f.name} onChange={(e) => patch(f.id, { name: e.target.value })} placeholder="Nombre" />
                <input
                  className="input emoji-input"
                  value={f.emojis}
                  onChange={(e) => patch(f.id, { emojis: e.target.value })}
                  placeholder="😂🔥 (hasta 3)"
                  title="WhatsApp asocia hasta 3 emojis a cada sticker"
                />
                <input className="input" value={f.tags} onChange={(e) => patch(f.id, { tags: e.target.value })} placeholder="etiquetas, separadas, por comas" />
                {f.tooBig && <span className="warn-text small">Pesa más de {MAX_MB} MB</span>}
              </div>
              <button className="icon-btn" onClick={() => remove(f.id)} aria-label="Quitar">
                <Trash2 size={18} />
              </button>
            </motion.li>
          ))}
          </AnimatePresence>
        </ul>
      )}
    </Modal>
  )
}
