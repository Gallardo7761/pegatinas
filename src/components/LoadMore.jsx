import { useEffect, useRef } from 'react'
import { motion } from 'motion/react'

export function LoadMore({ hasMore, loading, error, onLoadMore, count, total, noun }) {
  const ref = useRef(null)

  useEffect(() => {
    const el = ref.current
    if (!el || !hasMore || error) return
    const io = new IntersectionObserver(([e]) => e.isIntersecting && onLoadMore(), { rootMargin: '600px 0px' })
    io.observe(el)
    return () => io.disconnect()
  }, [hasMore, error, onLoadMore])

  if (!count) return null
  return (
    <div ref={ref} className="load-more">
      {error ? (
        <button className="btn ghost" onClick={onLoadMore}>
          No se pudo cargar · Reintentar
        </button>
      ) : hasMore ? (
        <button className="btn ghost" onClick={onLoadMore} disabled={loading}>
          {loading ? (
            <>
              <motion.span className="spinner" animate={{ rotate: 360 }} transition={{ repeat: Infinity, duration: 0.8, ease: 'linear' }} />
              Cargando…
            </>
          ) : (
            'Cargar más'
          )}
        </button>
      ) : (
        <span className="muted small">
          Eso es todo · {total ?? count} {noun}
        </span>
      )}
    </div>
  )
}
