export type PlatformId = 'prsocial' | 'instagram'

export type BotStatus = 'idle' | 'running' | 'paused'

export type LogTone = 'default' | 'success'

export interface LogEntry {
  id: number
  time: string
  message: string
  tone: LogTone
}
