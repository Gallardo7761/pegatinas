import { useEffect, useRef, useState } from 'react'
import { ImageUp, Save, Trash2, Undo2 } from 'lucide-react'
import { api } from '../api'
import { ACCEPT, isAnimated, MAX_MB, splitEmojis } from '../stickerForm'
import { Modal } from './Modal'
import { StickerArt } from './Sticker'
import { TagInput } from './TagInput'
import { useToast } from './Toast'

export function EditDialog({ sticker, onClose, onSaved, onDeleted }) {
  const notify = useToast()
  const [name, setName] = useState(sticker.name)
  const [emojis, setEmojis] = useState(sticker.emojis.join(''))
  const [tags, setTags] = useState(sticker.tags)
  const [file, setFile] = useState(null) // { file, previewUrl }
  const [busy, setBusy] = useState(null) // 'save' | 'delete'
  const input = useRef(null)

  useEffect(() => () => file && URL.revokeObjectURL(file.previewUrl), [file])

  const pick = (f) => {
    if (!f) return
    if (!ACCEPT.includes(f.type)) return notify('Ese formato no vale: WebP, PNG, GIF, JPG, WebM o MP4', 'warn')
    if (f.size > MAX_MB * 1024 * 1024) return notify(`Pesa más de ${MAX_MB} MB`, 'warn')
    setFile({ file: f, previewUrl: URL.createObjectURL(f) })
  }

  const save = async () => {
    setBusy('save')
    try {
      const updated = await api.updateSticker(sticker.id, {
        name: name.trim(),
        tags,
        emojis: splitEmojis(emojis),
        file: file?.file,
      })
      onSaved(updated)
      notify('Sticker guardado', 'ok')
      onClose()
    } catch (e) {
      notify(`No se pudo guardar: ${e.message}`, 'warn')
      setBusy(null)
    }
  }

  const remove = async () => {
    if (!confirm(`¿Borrar «${sticker.name}»? Desaparece de la biblioteca y de los packs en los que esté.`)) return
    setBusy('delete')
    try {
      await api.deleteSticker(sticker.id)
      onDeleted([sticker.id])
      notify('Sticker borrado')
      onClose()
    } catch (e) {
      notify(`No se pudo borrar: ${e.message}`, 'warn')
      setBusy(null)
    }
  }

  const animated = file ? isAnimated(file.file) : sticker.animated
  const format = file ? file.file.name.split('.').pop().toLowerCase() : sticker.format

  return (
    <Modal
      title="Editar sticker"
      onClose={onClose}
      footer={
        <>
          <button className="btn ghost danger" onClick={remove} disabled={!!busy}>
            <Trash2 size={18} /> {busy === 'delete' ? 'Borrando…' : 'Borrar'}
          </button>
          <span className="grow" />
          <button className="btn primary" onClick={save} disabled={!!busy || !name.trim()}>
            <Save size={18} /> {busy === 'save' ? (file ? 'Convirtiendo…' : 'Guardando…') : 'Guardar'}
          </button>
        </>
      }
    >
      <div className="edit-form">
        <div className="edit-art">
          <div
            className="art"
            onDragOver={(e) => e.preventDefault()}
            onDrop={(e) => (e.preventDefault(), pick(e.dataTransfer.files[0]))}
          >
            {file ? (
              file.file.type.startsWith('video/') ? (
                <video className="sticker-media" src={file.previewUrl} autoPlay loop muted playsInline />
              ) : (
                <img className="sticker-media" src={file.previewUrl} alt="" />
              )
            ) : (
              <StickerArt sticker={sticker} />
            )}
            <span className={`format ${animated ? 'anim' : ''}`}>{format}</span>
          </div>
          <div className="edit-art-actions">
            <button className="btn ghost sm" onClick={() => input.current.click()} disabled={!!busy}>
              <ImageUp size={16} /> Cambiar imagen
            </button>
            {file && (
              <button className="icon-btn" onClick={() => setFile(null)} title="Dejar la imagen de antes" aria-label="Dejar la imagen de antes">
                <Undo2 size={18} />
              </button>
            )}
          </div>
          <input ref={input} type="file" accept={ACCEPT} hidden onChange={(e) => (pick(e.target.files[0]), (e.target.value = ''))} />
        </div>
        <div className="edit-fields">
          <label className="field">
            <span>Nombre</span>
            <input value={name} onChange={(e) => setName(e.target.value)} maxLength={128} />
          </label>
          <label className="field">
            <span>Emojis</span>
            <input
              className="emoji-input"
              value={emojis}
              onChange={(e) => setEmojis(e.target.value)}
              placeholder="😂🔥 (hasta 3)"
              title="WhatsApp asocia hasta 3 emojis a cada sticker"
            />
          </label>
          <div className="field">
            <label htmlFor="edit-tags">Etiquetas</label>
            <TagInput id="edit-tags" value={tags} onChange={setTags} />
          </div>
        </div>
      </div>
    </Modal>
  )
}
