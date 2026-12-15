const wait = (ms = 350) => new Promise((r) => setTimeout(r, ms))

// Cursor = offset en string; la API real usa keyset
function page(list, cursor, limit) {
  const start = Number(cursor) || 0
  const end = start + limit
  return { items: list.slice(start, end), nextCursor: end < list.length ? String(end) : null, total: list.length }
}
const withStickers = (p) => ({ ...p, stickers: p.stickerIds.map((id) => stickers.find((s) => s.id === id)).filter(Boolean) })

export const PEOPLE = {
  u1: { id: 'u1', name: 'Alex', email: 'alex@ejemplo.dev', color: '#2c4b3b' },
  u2: { id: 'u2', name: 'Lucía', color: '#e2621a' },
  u3: { id: 'u3', name: 'Dani', color: '#5b6b61' },
  u4: { id: 'u4', name: 'Marta', color: '#1f6b45' },
  u5: { id: 'u5', name: 'Pablo', color: '#8f3d10' },
}

// [emoji, nombre, etiquetas, animado]
const SEED = [
  ['😂', 'Llorando de risa', ['risa', 'reacción'], false],
  ['💀', 'Me muero', ['risa', 'reacción'], false],
  ['🫠', 'Derretido', ['calor', 'meh'], true],
  ['🐸', 'Rana juzgona', ['animales', 'juicio'], false],
  ['🔥', 'Fuego', ['hype'], true],
  ['🥲', 'Sonrisa triste', ['meh'], false],
  ['🍕', 'Pizza time', ['comida', 'plan'], false],
  ['🍻', '¿Unas cañas?', ['plan', 'bar'], true],
  ['🐱', 'Gato sospechoso', ['animales', 'juicio'], false],
  ['🙃', 'Todo bien', ['meh', 'ironía'], false],
  ['👀', 'Mirando', ['cotilleo', 'reacción'], true],
  ['🤡', 'Payaso', ['ironía'], false],
  ['🦆', 'Pato', ['animales', 'random'], true],
  ['😴', 'Sueño', ['meh', 'mañanas'], false],
  ['🥳', 'Fiesta', ['hype', 'plan'], true],
  ['🤌', 'Ma che', ['reacción'], false],
  ['🧠', 'Cerebro galaxia', ['ironía'], true],
  ['🐶', 'Perrete feliz', ['animales'], false],
  ['☕', 'Café urgente', ['mañanas'], false],
  ['💅', 'Slay', ['hype', 'ironía'], false],
  ['🫡', 'A sus órdenes', ['reacción'], false],
  ['🌮', 'Taco martes', ['comida'], false],
  ['🚀', 'Despegando', ['hype'], true],
  ['😤', 'Indignado', ['reacción'], false],
  ['🦖', 'Dino', ['animales', 'random'], true],
  ['🍿', 'Palomitas', ['cotilleo'], true],
  ['🤝', 'Trato hecho', ['plan'], false],
  ['🥶', 'Congelado', ['frío'], true],
  ['🫶', 'Te quiero', ['amor'], false],
  ['🐧', 'Pingüino', ['animales', 'frío'], false],
  ['🤯', 'Mind blown', ['reacción', 'hype'], true],
  ['🎮', 'Viciando', ['plan', 'juegos'], false],
]

const uploaderIds = Object.keys(PEOPLE)
let stickers = SEED.map(([emoji, name, tags, animated], i) => ({
  id: `s${i + 1}`,
  name,
  emoji,
  emojis: [emoji],
  tags,
  animated,
  format: animated ? (i % 2 ? 'webm' : 'gif') : i % 3 ? 'webp' : 'png',
  url: null,
  uploader: PEOPLE[uploaderIds[(i * 7) % uploaderIds.length]],
  createdAt: new Date(Date.now() - i * 36e5 * 9).toISOString(),
  uses: (i * 37) % 120,
}))

let packs = [
  {
    id: 'p1',
    name: 'Reacciones del grupo',
    publisher: 'Lucía',
    trayStickerId: 's1',
    stickerIds: ['s1', 's2', 's4', 's6', 's9', 's10', 's12', 's16', 's21', 's24'],
    animated: false,
    createdBy: PEOPLE.u2,
    createdAt: new Date(Date.now() - 864e5 * 3).toISOString(),
    downloads: 14,
  },
  {
    id: 'p2',
    name: 'Hype animado',
    publisher: 'Alex',
    trayStickerId: 's5',
    stickerIds: ['s5', 's15', 's23', 's31', 's17', 's11'],
    animated: true,
    createdBy: PEOPLE.u1,
    createdAt: new Date(Date.now() - 864e5).toISOString(),
    downloads: 6,
  },
]

let session = null

export async function me() {
  await wait(200)
  return session
}

export async function login() {
  await wait(700)
  session = PEOPLE.u1
  return session
}

export async function logout() {
  await wait(150)
  session = null
}

export async function listStickers({ q = '', type = 'all', tag, uploader, sort = 'recent', cursor, limit = 24 } = {}) {
  await wait()
  const needle = q.trim().toLowerCase()
  const list = stickers
    .filter((s) => type === 'all' || (type === 'animated') === s.animated)
    .filter((s) => !tag || s.tags.includes(tag))
    .filter((s) => !uploader || s.uploader?.id === uploader)
    .filter((s) => !needle || s.name.toLowerCase().includes(needle) || s.tags.some((t) => t.includes(needle)) || s.emojis.some((e) => needle.includes(e)))
    .sort((a, b) => (sort === 'popular' ? b.uses - a.uses : b.createdAt.localeCompare(a.createdAt)))
  return page(list, cursor, limit)
}

export async function stickerFacets() {
  await wait(150)
  const count = {}
  const uploaders = new Map()
  stickers.forEach((s) => {
    s.tags.forEach((t) => (count[t] = (count[t] ?? 0) + 1))
    if (s.uploader) uploaders.set(s.uploader.id, s.uploader)
  })
  const tags = Object.entries(count).sort((a, b) => b[1] - a[1]).slice(0, 14).map(([tag, n]) => ({ tag, count: n }))
  return { tags, uploaders: [...uploaders.values()] }
}

export async function uploadStickers(items) {
  await wait(900)
  const created = items.map((it, i) => ({
    id: `up${Date.now()}${i}`,
    name: it.name || 'Sin nombre',
    emoji: it.emojis[0] ?? '✨',
    emojis: it.emojis,
    tags: it.tags,
    animated: it.animated,
    format: it.file.name.split('.').pop().toLowerCase(),
    url: it.previewUrl,
    mime: it.file.type,
    uploader: session,
    createdAt: new Date().toISOString(),
    uses: 0,
  }))
  stickers = [...created, ...stickers]
  return created
}

export async function listTags() {
  await wait(120)
  const count = {}
  stickers.forEach((s) => s.tags.forEach((t) => (count[t] = (count[t] ?? 0) + 1)))
  return Object.entries(count).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([tag, n]) => ({ tag, count: n }))
}

function mine(id) {
  const s = stickers.find((x) => x.id === id)
  if (!s) throw Object.assign(new Error('Ese sticker no existe'), { status: 404 })
  if (s.uploader?.id !== session?.id) throw Object.assign(new Error('Solo quien subió el sticker puede tocarlo'), { status: 403 })
  return s
}

export async function updateSticker(id, { name, tags, emojis, file }) {
  await wait(file ? 800 : 300)
  const s = mine(id)
  const next = { ...s, name, tags, emojis, emoji: emojis[0] ?? s.emoji }
  if (file) {
    Object.assign(next, {
      url: URL.createObjectURL(file),
      mime: file.type,
      animated: file.type === 'image/gif' || file.type.startsWith('video/'),
      format: file.name.split('.').pop().toLowerCase(),
    })
  }
  stickers = stickers.map((x) => (x.id === id ? next : x))
  return next
}

export async function deleteSticker(id) {
  await wait(250)
  mine(id)
  stickers = stickers.filter((x) => x.id !== id)
}

export async function deleteStickers(ids) {
  await wait(400)
  const deleted = stickers.filter((s) => ids.includes(s.id) && s.uploader?.id === session?.id).map((s) => s.id)
  stickers = stickers.filter((s) => !deleted.includes(s.id))
  return { deleted }
}

export async function listPacks({ cursor, limit = 12 } = {}) {
  await wait()
  return page(packs.map(withStickers), cursor, limit)
}

export async function createPack(draft) {
  await wait(500)
  const pack = {
    ...draft,
    id: `p${Date.now()}`,
    createdBy: session,
    createdAt: new Date().toISOString(),
    downloads: 0,
  }
  packs = [pack, ...packs]
  return withStickers(pack)
}

export async function deletePack(id) {
  await wait(250)
  packs = packs.filter((p) => p.id !== id)
}

export async function downloadPack() {
  await wait(600)
  return { simulated: true }
}
