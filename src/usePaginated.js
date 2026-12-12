import { useCallback, useEffect, useRef, useState } from 'react'

const INITIAL = { items: [], cursor: null, hasMore: false, total: null, loading: true, loadingMore: false, error: null }

/**
 * Lista paginada por cursor. `fetchPage(cursor)` debe devolver { items, nextCursor, total? }.
 * Al cambiar `deps` vuelve a la primera página (manteniendo los items viejos visibles hasta que llegan los nuevos)
 * y descarta respuestas que lleguen tarde de peticiones anteriores.
 */
export function usePaginated(fetchPage, deps) {
  const [state, setState] = useState(INITIAL)
  const stateRef = useRef(state)
  stateRef.current = state
  const fetchRef = useRef(fetchPage)
  fetchRef.current = fetchPage
  const reqId = useRef(0)

  useEffect(() => {
    const id = ++reqId.current
    setState((s) => ({ ...s, loading: true, loadingMore: false, error: null }))
    fetchRef
      .current(null)
      .then((res) => {
        if (id !== reqId.current) return
        setState({ ...INITIAL, items: res.items, cursor: res.nextCursor, hasMore: !!res.nextCursor, total: res.total ?? null, loading: false })
      })
      .catch((error) => id === reqId.current && setState((s) => ({ ...s, loading: false, error })))
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps)

  const loadMore = useCallback(() => {
    const s = stateRef.current
    if (!s.hasMore || s.loading || s.loadingMore) return
    const id = reqId.current
    setState((p) => ({ ...p, loadingMore: true, error: null }))
    fetchRef
      .current(s.cursor)
      .then((res) => {
        if (id !== reqId.current) return
        setState((p) => {
          const seen = new Set(p.items.map((x) => x.id))
          return {
            ...p,
            items: [...p.items, ...res.items.filter((x) => !seen.has(x.id))],
            cursor: res.nextCursor,
            hasMore: !!res.nextCursor,
            total: res.total ?? p.total,
            loadingMore: false,
          }
        })
      })
      .catch((error) => id === reqId.current && setState((p) => ({ ...p, loadingMore: false, error })))
  }, [])

  // Para cambios locales (p. ej. borrar un pack) sin volver a pedir la lista
  const update = useCallback((fn) => setState((p) => ({ ...p, ...fn(p) })), [])

  return { ...state, loadMore, update }
}
