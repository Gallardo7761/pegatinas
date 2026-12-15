import { useId, useMemo, useRef, useState } from 'react'
import { Plus, X } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { MAX_TAGS, normalizeTag } from '../stickerForm'
import { useTags } from '../useTags'

const MAX_OPTIONS = 8

// extra: etiquetas aún sin guardar que también se sugieren
export function TagInput({ value, onChange, extra = [], placeholder = 'Añade etiquetas…', id: idProp }) {
  const existing = useTags()
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(0)
  const [place, setPlace] = useState({ up: false, max: 240 })
  const box = useRef(null)
  const input = useRef(null)
  const autoId = useId()
  const listId = `${idProp ?? autoId}-list`

  const needle = normalizeTag(text)
  const full = value.length >= MAX_TAGS

  const options = useMemo(() => {
    const known = new Map(existing.map((t) => [t.tag, t.count]))
    extra.forEach((t) => !known.has(t) && known.set(t, 0))
    const chosen = new Set(value)
    const matches = [...known]
      .filter(([t]) => !chosen.has(t) && (!needle || t.includes(needle)))
      // Primero las que empiezan por lo escrito, luego por uso
      .sort(([a, na], [b, nb]) => Number(b.startsWith(needle)) - Number(a.startsWith(needle)) || nb - na || a.localeCompare(b))
      .slice(0, MAX_OPTIONS)
      .map(([tag, count]) => ({ tag, count }))
    const canCreate = needle && !known.has(needle) && !chosen.has(needle)
    return canCreate ? [...matches, { tag: needle, create: true }] : matches
  }, [existing, extra, value, needle])

  const add = (...raw) => {
    const next = [...value]
    raw.map(normalizeTag).forEach((t) => t && !next.includes(t) && next.length < MAX_TAGS && next.push(t))
    if (next.length !== value.length) onChange(next)
    setText('')
    setActive(0)
  }
  // Comas que no pasan por onKeyDown, p. ej. al pegar «risa, grupo»
  const type = (v) => {
    const parts = v.split(',')
    const last = parts.pop()
    if (parts.length) add(...parts)
    setText(last)
    setOpen(true)
    setActive(0)
  }
  const remove = (t) => onChange(value.filter((x) => x !== t))

  const onKeyDown = (e) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      setOpen(true)
      if (options.length) setActive((a) => (a + (e.key === 'ArrowDown' ? 1 : -1) + options.length) % options.length)
    } else if (e.key === 'Enter') {
      e.preventDefault()
      if (open && options[active]) add(options[active].tag)
      else if (needle) add(needle)
    } else if (e.key === ',') {
      e.preventDefault()
      if (needle) add(needle)
    } else if (e.key === 'Backspace' && !text && value.length) {
      remove(value[value.length - 1])
    } else if (e.key === 'Escape' && open) {
      // Que no cierre también el modal
      e.stopPropagation()
      e.nativeEvent.stopImmediatePropagation()
      setOpen(false)
    }
  }

  const show = open && !full && options.length > 0

  const measure = () => {
    const r = box.current.getBoundingClientRect()
    const clip = box.current.closest('.modal-body')?.getBoundingClientRect() ?? { top: 0, bottom: window.innerHeight }
    const below = clip.bottom - r.bottom - 8
    const above = r.top - clip.top - 8
    const up = below < 200 && above > below
    setPlace({ up, max: Math.max(120, Math.min(240, up ? above : below)) })
  }

  return (
    <div ref={box} className={`tag-input ${show ? 'open' : ''}`} onMouseDown={(e) => e.target === e.currentTarget && (e.preventDefault(), input.current.focus())}>
      {value.map((t) => (
        <span key={t} className="tag-chip">
          #{t}
          <button type="button" onClick={() => remove(t)} aria-label={`Quitar ${t}`}>
            <X size={12} strokeWidth={3} />
          </button>
        </span>
      ))}
      <input
        ref={input}
        id={idProp}
        value={text}
        disabled={full}
        placeholder={full ? `Máximo ${MAX_TAGS}` : value.length ? '' : placeholder}
        onChange={(e) => type(e.target.value)}
        onFocus={() => (measure(), setOpen(true))}
        onBlur={() => (setOpen(false), needle && add(needle))}
        onKeyDown={onKeyDown}
        role="combobox"
        aria-expanded={show}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={show ? `${listId}-${active}` : undefined}
      />
      <AnimatePresence>
        {show && (
          <motion.ul
            id={listId}
            role="listbox"
            className={`tag-options ${place.up ? 'up' : ''}`}
            style={{ maxHeight: place.max }}
            initial={{ opacity: 0, y: place.up ? 4 : -4 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.12 }}
          >
            {options.map((o, i) => (
              <li
                key={o.create ? '+' + o.tag : o.tag}
                id={`${listId}-${i}`}
                role="option"
                aria-selected={i === active}
                className={i === active ? 'active' : ''}
                // mousedown: antes del blur del input
                onMouseDown={(e) => (e.preventDefault(), add(o.tag))}
                onMouseEnter={() => setActive(i)}
              >
                {o.create ? (
                  <>
                    <Plus size={14} /> Crear <b>#{o.tag}</b>
                  </>
                ) : (
                  <>
                    #{o.tag}
                    {o.count > 0 && <span className="muted">{o.count}</span>}
                  </>
                )}
              </li>
            ))}
          </motion.ul>
        )}
      </AnimatePresence>
    </div>
  )
}
