const BASE = import.meta.env.VITE_API_URL ?? '/api'

// Spring deja el token CSRF en la cookie XSRF-TOKEN y lo espera de vuelta en X-XSRF-TOKEN
function csrfHeader(method = 'GET') {
  if (['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) return {}
  const token = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/)?.[1]
  return token ? { 'X-XSRF-TOKEN': decodeURIComponent(token) } : {}
}

// Los errores llegan como ProblemDetail: { status, title, detail }
async function fail(res) {
  let msg = ''
  try {
    const text = await res.text()
    try {
      const body = JSON.parse(text)
      msg = body.detail || body.title || ''
    } catch {
      // Las páginas de error de Cloudflare o nginx son HTML: mejor un mensaje propio
      msg = text.trimStart().startsWith('<') ? '' : text.slice(0, 300)
    }
  } catch {}
  if (res.status === 401 && !msg) msg = 'Inicia sesión para continuar'
  if (res.status === 403 && !msg) msg = 'No tienes permiso (¿ha caducado la sesión? recarga la página)'
  if (res.status === 413 && !msg) msg = 'Demasiado grande para subirlo de una vez'
  if ([502, 503, 504, 520, 521, 522, 523, 524].includes(res.status) && !msg)
    msg = 'El servidor no responde o ha tardado demasiado; prueba en un momento'
  const err = new Error(msg || `${res.status} ${res.statusText}`)
  err.status = res.status
  throw err
}

async function request(path, opts = {}) {
  const res = await fetch(BASE + path, {
    credentials: 'include',
    ...opts,
    headers: { ...csrfHeader(opts.method), ...opts.headers },
  })
  if (!res.ok) await fail(res)
  return res
}

async function http(path, opts) {
  const res = await request(path, opts)
  return res.status === 204 ? null : res.json()
}

const json = (method, body) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body),
})

export const me = () => http('/auth/me').catch(() => null)

export function login() {
  window.location.href = `${BASE}/auth/login?redirect=${encodeURIComponent(location.href)}`
  return new Promise(() => {})
}

export const logout = () => http('/auth/logout', { method: 'POST' })

function qs(params) {
  const u = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => v != null && v !== '' && v !== 'all' && u.set(k, v))
  const s = u.toString()
  return s ? `?${s}` : ''
}

export const listStickers = (params = {}) => http(`/stickers${qs(params)}`)
export const stickerFacets = () => http('/stickers/facets')

export function uploadStickers(items) {
  const fd = new FormData()
  items.forEach((it) => {
    fd.append('files', it.file)
    fd.append(
      'meta',
      JSON.stringify({ name: it.name, tags: it.tags, emojis: it.emojis, animated: it.animated }),
    )
  })
  return http('/stickers', { method: 'POST', body: fd })
}

export function updateSticker(id, { name, tags, emojis, file }) {
  const fd = new FormData()
  fd.append('meta', JSON.stringify({ name, tags, emojis }))
  if (file) fd.append('file', file)
  return http(`/stickers/${id}`, { method: 'PATCH', body: fd })
}
export const deleteSticker = (id) => http(`/stickers/${id}`, { method: 'DELETE' })
// → { deleted: [ids] }; ignora los que no son del usuario
export const deleteStickers = (ids) => http('/stickers/delete', json('POST', { ids }))
export const listTags = () => http('/stickers/tags')

export const listPacks = (params = {}) => http(`/packs${qs(params)}`)
export const createPack = (draft) => http('/packs', json('POST', draft))
export const deletePack = (id) => http(`/packs/${id}`, { method: 'DELETE' })

// Por fetch y no navegando, para poder enseñar el error
export async function downloadPack(pack) {
  const res = pack.id
    ? await request(`/packs/${pack.id}/download`)
    : await request('/packs/export', json('POST', pack))
  const blob = await res.blob()
  const fromServer = res.headers.get('Content-Disposition')?.match(/filename="?([^";]+)"?/)?.[1]
  const a = Object.assign(document.createElement('a'), {
    href: URL.createObjectURL(blob),
    download: fromServer || `${pack.name || 'pack'}.wastickers`,
  })
  a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  return {}
}
