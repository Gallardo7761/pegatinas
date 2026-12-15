import { useEffect, useState } from 'react'
import { api } from './api'

let cache = null
let inflight = null
const subscribers = new Set()

function load() {
  inflight ??= api
    .listTags()
    .then((tags) => {
      cache = tags
      subscribers.forEach((fn) => fn(tags))
    })
    .catch(() => {})
    .finally(() => (inflight = null))
}

export function refreshTags() {
  cache = null
  load()
}

export function useTags() {
  const [tags, setTags] = useState(cache ?? [])
  useEffect(() => {
    subscribers.add(setTags)
    if (cache) setTags(cache)
    else load()
    return () => subscribers.delete(setTags)
  }, [])
  return tags
}
