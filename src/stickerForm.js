export const ACCEPT = 'image/webp,image/png,image/gif,image/jpeg,video/webm,video/mp4'
export const MAX_MB = 8
export const MAX_TAGS = 10
const MAX_TAG_LENGTH = 40

export const isAnimated = (f) => f.type === 'image/gif' || f.type.startsWith('video/')
export const splitEmojis = (s) => [...new Intl.Segmenter().segment(s.replace(/\s/g, ''))].map((x) => x.segment).slice(0, 3)

// Igual que StickerService.tags()
export const normalizeTag = (t) =>
  t.replace(/,/g, ' ').trim().replace(/^#+/, '').replace(/\s+/g, ' ').toLowerCase().slice(0, MAX_TAG_LENGTH)
