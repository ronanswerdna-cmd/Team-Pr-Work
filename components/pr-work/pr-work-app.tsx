'use client'

import { useCallback, useEffect, useRef, useState } from 'react'
import {
  BRIDGE_METHODS,
  type PendingBridgeCall,
  type PrWorkBridge,
} from '@/lib/pr-work/bridge'
import { GOOGLE_HOME } from '@/lib/pr-work/browser'
import {
  PLATFORM_ORDER,
  PLATFORMS,
  STATUS_ALIASES,
} from '@/lib/pr-work/platforms'
import type { BotStatus, LogEntry, PlatformId } from '@/lib/pr-work/types'
import { cn } from '@/lib/utils'
import { ActivityPanel } from './activity-panel'
import { BotControl } from './bot-control'
import { BrandMark } from './brand'
import { BrowserLauncher } from './browser-launcher'
import { ConnectionCard } from './connection-card'
import { InAppBrowser } from './in-app-browser'
import { SplashScreen } from './splash-screen'
import { StatusBadge } from './status-badge'

const MAX_LOGS = 24

function clockTime() {
  const now = new Date()
  return [now.getHours(), now.getMinutes(), now.getSeconds()]
    .map((part) => String(part).padStart(2, '0'))
    .join(':')
}

export function PrWorkApp() {
  const [splashDone, setSplashDone] = useState(false)
  const [connections, setConnections] = useState<Record<PlatformId, boolean>>({
    prsocial: false,
    instagram: false,
  })
  const [status, setStatus] = useState<BotStatus>('idle')
  const [taskCount, setTaskCount] = useState(0)
  const [logs, setLogs] = useState<LogEntry[]>([])
  const [browserUrl, setBrowserUrl] = useState<string | null>(null)

  const logSequence = useRef(0)
  const bothConnected = connections.prsocial && connections.instagram
  const connectedCount = Number(connections.prsocial) + Number(connections.instagram)

  const applyConnection = useCallback((platform: PlatformId, connected: boolean) => {
    setConnections((previous) =>
      previous[platform] === connected ? previous : { ...previous, [platform]: connected },
    )
  }, [])

  const updateTaskCount = useCallback((value: number) => {
    const next = Math.trunc(Number(value))
    if (!Number.isFinite(next) || next < 0) return
    setTaskCount(next)
  }, [])

  const updateBotStatus = useCallback((value: string) => {
    const next = STATUS_ALIASES[String(value ?? '').trim().toLowerCase()]
    if (next) setStatus(next)
  }, [])

  const appendLog = useCallback((message: unknown) => {
    const text = typeof message === 'string' ? message.trim() : ''
    if (!text) return
    const entry: LogEntry = {
      id: ++logSequence.current,
      time: clockTime(),
      message: text,
      tone: 'default',
    }
    setLogs((previous) => [...previous, entry].slice(-MAX_LOGS))
  }, [])

  // Expose the JS bridge the Android WebView calls into, then drain early calls.
  useEffect(() => {
    const bridge: PrWorkBridge = {
      setPrConnected: (connected) => applyConnection('prsocial', Boolean(connected)),
      setIgConnected: (connected) => applyConnection('instagram', Boolean(connected)),
      updateTaskCount: (count) => updateTaskCount(count),
      updateBotLog: (message) => appendLog(message),
      updateBotStatus: (value) => updateBotStatus(value),
    }

    window.__prWorkBridge = bridge

    const pending: PendingBridgeCall[] = Array.isArray(window.__prWorkQueue)
      ? window.__prWorkQueue
      : []
    window.__prWorkQueue = []
    for (const [name, args] of pending) {
      const method = bridge[name] as unknown as (...methodArgs: unknown[]) => void
      method(...args)
    }

    // Fallback when the <head> bootstrap did not run (e.g. client-side remount).
    for (const name of BRIDGE_METHODS) {
      ;(window as unknown as Record<string, unknown>)[name] = (...args: unknown[]) => {
        const method = window.__prWorkBridge?.[name] as unknown as
          | ((...methodArgs: unknown[]) => void)
          | undefined
        method?.(...args)
      }
    }

    return () => {
      window.__prWorkBridge = undefined
    }
  }, [applyConnection, appendLog, updateTaskCount, updateBotStatus])

  // The bot cannot keep running once an account is disconnected.
  useEffect(() => {
    if (status !== 'running' || bothConnected) return
    window.AndroidBridge?.toggleBot?.(false)
    setStatus('paused')
  }, [status, bothConnected])

  const handleConnect = useCallback((platform: PlatformId) => {
    window.AndroidBridge?.openLogin?.(PLATFORMS[platform].site)
  }, [])

  const handleOpenBrowser = useCallback((url?: string) => {
    const target = url?.trim() || GOOGLE_HOME
    const bridge = window.AndroidBridge

    if (bridge?.openBrowser) {
      bridge.openBrowser(target)
      return
    }

    // Web preview only: the in-app browser sheet replaces the native WebView.
    setBrowserUrl(target)
  }, [])

  const handleCloseBrowser = useCallback(() => setBrowserUrl(null), [])

  const handleToggleBot = useCallback(() => {
    if (status === 'running') {
      window.AndroidBridge?.toggleBot?.(false)
      setStatus('paused')
      return
    }

    if (!bothConnected) return
    window.AndroidBridge?.toggleBot?.(true)
    setStatus('running')
  }, [status, bothConnected])

  return (
    <>
      <main
        inert={!splashDone || browserUrl !== null}
        data-revealed={splashDone}
        className="relative mx-auto min-h-dvh w-full max-w-[430px] bg-background pb-44 sm:border-x sm:border-white/[0.06]"
      >
        <header className="flex items-center justify-between gap-3 px-5 pb-2 pt-[max(env(safe-area-inset-top),1.35rem)] pr-reveal">
          <BrandMark />
          <div className="flex flex-col items-end gap-1.5">
            <h1 className="font-display text-[12px] font-bold uppercase tracking-[0.2em] text-foreground">
              PR Work
            </h1>
            <StatusBadge status={status} />
          </div>
        </header>

        <BrowserLauncher
          onOpen={handleOpenBrowser}
          className="mt-5 pr-reveal"
          style={{ animationDelay: '30ms' }}
        />

        <section
          aria-labelledby="connexions-titre"
          className="mt-5 px-5"
        >
          <div className="mb-3 flex items-center justify-between gap-3">
            <h2
              id="connexions-titre"
              className="font-display text-[11px] font-semibold uppercase tracking-[0.18em] text-muted-foreground"
            >
              Connexions
            </h2>
            <span className="inline-flex items-center gap-2 text-[11.5px] font-medium text-muted-foreground">
              <span aria-hidden="true" className="flex items-center gap-1">
                {PLATFORM_ORDER.map((id) => (
                  <span
                    key={id}
                    className={cn(
                      'h-1 w-4 rounded-full transition-colors duration-300',
                      connections[id] ? 'bg-success' : 'bg-surface',
                    )}
                  />
                ))}
              </span>
              <span>
                <span className="font-semibold tabular-nums text-foreground">
                  {connectedCount}
                </span>{' '}
                / 2 comptes actifs
              </span>
            </span>
          </div>

          <div className="flex flex-col gap-3">
            {PLATFORM_ORDER.map((id, index) => (
              <ConnectionCard
                key={id}
                platform={PLATFORMS[id]}
                connected={connections[id]}
                onConnect={handleConnect}
                className="pr-reveal"
                style={{ animationDelay: `${70 + index * 60}ms` }}
              />
            ))}
          </div>
        </section>

        <ActivityPanel
          taskCount={taskCount}
          status={status}
          logs={logs}
          className="mt-5 pr-reveal"
          style={{ animationDelay: '190ms' }}
        />

        <BotControl
          ready={bothConnected}
          status={status}
          onToggle={handleToggleBot}
          reveal={splashDone}
        />
      </main>

      {browserUrl && <InAppBrowser initialUrl={browserUrl} onClose={handleCloseBrowser} />}

      {!splashDone && <SplashScreen onDone={() => setSplashDone(true)} />}
    </>
  )
}
