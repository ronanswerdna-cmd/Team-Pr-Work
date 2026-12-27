import type { BotStatus, PlatformId } from './types'

export interface PlatformConfig {
  id: PlatformId
  step: number
  name: string
  /** Short key forwarded to window.AndroidBridge.openLogin(site): "pr" or "ig". */
  site: 'pr' | 'ig'
}

export const PLATFORM_ORDER: PlatformId[] = ['prsocial', 'instagram']

export const PLATFORMS: Record<PlatformId, PlatformConfig> = {
  prsocial: {
    id: 'prsocial',
    step: 1,
    name: 'PR.SOCIAL',
    site: 'pr',
  },
  instagram: {
    id: 'instagram',
    step: 2,
    name: 'INSTAGRAM',
    site: 'ig',
  },
}

export const STATUS_LABELS: Record<BotStatus, string> = {
  idle: 'En attente',
  running: 'En cours',
  paused: 'En pause',
}

export const STATUS_ALIASES: Record<string, BotStatus> = {
  idle: 'idle',
  'en attente': 'idle',
  attente: 'idle',
  running: 'running',
  'en cours': 'running',
  cours: 'running',
  paused: 'paused',
  'en pause': 'paused',
  pause: 'paused',
}
