import * as mock from './mock'
import * as http from './http'

export const USE_MOCK = import.meta.env.VITE_USE_MOCK !== 'false'
export const api = USE_MOCK ? mock : http

export const PACK_MIN = 3
export const PACK_MAX = 30
