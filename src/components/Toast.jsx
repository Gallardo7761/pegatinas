import { createContext, useCallback, useContext, useState } from 'react'
import { CheckCircle2, Info, TriangleAlert } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { bouncy } from '../motion'

const Ctx = createContext(() => {})
const ICONS = { info: Info, ok: CheckCircle2, warn: TriangleAlert }

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const notify = useCallback((msg, kind = 'info') => {
    const id = Math.random()
    setToasts((t) => [...t, { id, msg, kind }])
    setTimeout(() => setToasts((t) => t.filter((x) => x.id !== id)), 3200)
  }, [])

  return (
    <Ctx.Provider value={notify}>
      {children}
      <div className="toasts" role="status">
        <AnimatePresence initial={false}>
          {toasts.map((t) => {
            const Icon = ICONS[t.kind] ?? Info
            return (
              <motion.div
                key={t.id}
                layout
                className={`toast ${t.kind}`}
                initial={{ opacity: 0, y: -16, scale: 0.9 }}
                animate={{ opacity: 1, y: 0, scale: 1 }}
                exit={{ opacity: 0, scale: 0.9, transition: { duration: 0.15 } }}
                transition={bouncy}
              >
                <Icon size={18} /> {t.msg}
              </motion.div>
            )
          })}
        </AnimatePresence>
      </div>
    </Ctx.Provider>
  )
}

export const useToast = () => useContext(Ctx)
