import { useEffect, useRef, useState } from 'react'
import { KeyRound, LogOut, Package, Images, Upload } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { spring } from '../motion'
import { useAuth } from '../auth'
import { Avatar } from './Sticker'

export function Logo() {
  return <img className="logo" src="/favicon.svg" alt="" />
}

function UserMenu() {
  const { user, loading, login, logout } = useAuth()
  const [open, setOpen] = useState(false)
  const ref = useRef(null)

  useEffect(() => {
    const close = (e) => !ref.current?.contains(e.target) && setOpen(false)
    document.addEventListener('mousedown', close)
    return () => document.removeEventListener('mousedown', close)
  }, [])

  if (loading) return <span className="avatar skeleton" style={{ '--size': '36px' }} />
  if (!user)
    return (
      <button className="btn ghost" onClick={login}>
        <KeyRound size={18} /> <span className="hide-sm">Entrar con SSO</span>
      </button>
    )

  return (
    <div className="menu" ref={ref}>
      <button className="avatar-btn" onClick={() => setOpen((o) => !o)} aria-expanded={open}>
        <Avatar person={user} size={36} />
      </button>
      <AnimatePresence>
        {open && (
          <motion.div
            className="menu-pop"
            initial={{ opacity: 0, scale: 0.92, y: -6 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.92, y: -6 }}
            transition={spring}
            style={{ transformOrigin: 'top right' }}
          >
          <div className="menu-user">
            <strong>{user.name}</strong>
            <span className="muted">{user.email}</span>
          </div>
          <button className="menu-item" onClick={logout}>
              <LogOut size={16} /> Cerrar sesión
            </button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

export function Header({ view, onView, packCount, onUpload }) {
  return (
    <header className="header">
      <div className="header-inner">
        <a className="brand" href="#" onClick={(e) => (e.preventDefault(), onView('library'))}>
          <Logo /> <span>Pegatinas</span>
        </a>
        <nav className="tabs">
          <button className={view === 'library' ? 'on' : ''} onClick={() => onView('library')}>
            {view === 'library' && <motion.span layoutId="tab-pill" className="pill" transition={spring} />}
            <Images size={17} /> Biblioteca
          </button>
          <button className={view === 'packs' ? 'on' : ''} onClick={() => onView('packs')}>
            {view === 'packs' && <motion.span layoutId="tab-pill" className="pill" transition={spring} />}
            <Package size={17} /> Packs{' '}
            {packCount != null && (
              <motion.span key={packCount} className="count" initial={{ scale: 1.6 }} animate={{ scale: 1 }}>
                {packCount}
              </motion.span>
            )}
          </button>
        </nav>
        <div className="header-actions">
          <button className="btn primary" onClick={onUpload}>
            <Upload size={18} /> <span className="hide-sm">Subir</span>
          </button>
          <UserMenu />
        </div>
      </div>
    </header>
  )
}
