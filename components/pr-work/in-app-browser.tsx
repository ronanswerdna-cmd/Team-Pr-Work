'use client'

import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ChevronLeft, Home, Lock, Search, X } from 'lucide-react'
import {
  blocksEmbedding,
  googleQueryOf,
  googleSearchUrl,
  hostOf,
  isGoogleHome,
  readableUrl,
  resolveBrowserInput,
} from '@/lib/pr-work/browser'
import { BrowserStartPage } from './browser-start-page'

interface BrowserHistory {
  entries: Array<string | null>
  cursor: number
}

const LOADING_FALLBACK_MS = 5000
const VISITED_LIMIT = 6

export function InAppBrowser({
  initialUrl = null,
  onClose,
}: {
  initialUrl?: string | null
  onClose: () => void
}) {
  const panelRef = useRef<HTMLDivElement>(null)
  const onCloseRef = useRef(onClose)
  onCloseRef.current = onClose

  const [history, setHistory] = useState<BrowserHistory>(() => ({
    entries: [initialUrl && !isGoogleHome(initialUrl) ? initialUrl : null],
    cursor: 0,
  }))
  const [address, setAddress] = useState(() =>
    initialUrl && !isGoogleHome(initialUrl) ? readableUrl(initialUrl) : '',
  )
  const [loading, setLoading] = useState(false)

  const current = history.entries[history.cursor]
  const blocked = current !== null && blocksEmbedding(current)
  const searchQuery = useMemo(() => googleQueryOf(current), [current])

  const visited = useMemo(() => {
    const seen = new Set<string>()
    const urls: string[] = []
    for (const entry of history.entries) {
      if (!entry || isGoogleHome(entry) || seen.has(entry)) continue
      seen.add(entry)
      urls.push(entry)
    }
    return urls.slice(-VISITED_LIMIT).reverse()
  }, [history.entries])

  const pushEntry = useCallback((url: string) => {
    const entry = isGoogleHome(url) ? null : url
    setHistory((previous) => ({
      entries: [...previous.entries.slice(0, previous.cursor + 1), entry],
      cursor: previous.cursor + 1,
    }))
    setAddress(entry ? readableUrl(entry) : '')
  }, [])

  const goBack = useCallback(() => {
    setHistory((previous) =>
      previous.cursor > 0 ? { ...previous, cursor: previous.cursor - 1 } : previous,
    )
  }, [])

  const goHome = useCallback(() => {
    setHistory((previous) => {
      if (previous.entries[previous.cursor] === null) return previous
      return {
        entries: [...previous.entries.slice(0, previous.cursor + 1), null],
        cursor: previous.cursor + 1,
      }
    })
    setAddress('')
  }, [])

  const handleStartSearch = useCallback(
    (query: string) => pushEntry(googleSearchUrl(query)),
    [pushEntry],
  )

  const handleAddressSubmit = (event: React.FormEvent) => {
    event.preventDefault()
    pushEntry(resolveBrowserInput(address))
    panelRef.current?.focus()
  }

  // Keep the address bar and loading state in sync with the current history entry.
  useEffect(() => {
    const entry = history.entries[history.cursor]
    setAddress(entry ? readableUrl(entry) : '')
    setLoading(entry !== null)
  }, [history])

  // Frames can take long or never fire onLoad (blocked content); stop the bar anyway.
  useEffect(() => {
    if (!loading) return
    const timer = window.setTimeout(() => setLoading(false), LOADING_FALLBACK_MS)
    return () => window.clearTimeout(timer)
  }, [loading, current])

  useEffect(() => {
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    panelRef.current?.focus()

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        onCloseRef.current()
      }
    }
    document.addEventListener('keydown', handleKeyDown)

    return () => {
      document.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [])

  return (
    <div
      ref={panelRef}
      role="dialog"
      aria-modal="true"
      aria-label="Navigateur intégré"
      tabIndex={-1}
      className="fixed inset-0 z-50 flex justify-center bg-backdrop outline-none motion-safe:animate-[pr-fade-in_160ms_ease-out]"
    >
      <div className="flex h-dvh w-full max-w-[430px] flex-col bg-background sm:border-x sm:border-white/[0.06]">
        <div className="border-b border-border bg-card pt-[max(env(safe-area-inset-top),0.55rem)]">
          <div className="flex items-center gap-1 px-2 pb-2">
            <ToolbarButton label="Fermer le navigateur" onClick={onClose}>
              <X aria-hidden="true" className="size-[18px]" />
            </ToolbarButton>
            <ToolbarButton
              label="Page précédente"
              onClick={goBack}
              disabled={history.cursor === 0}
            >
              <ChevronLeft aria-hidden="true" className="size-5" />
            </ToolbarButton>

            <form role="search" onSubmit={handleAddressSubmit} className="min-w-0 flex-1">
              <label htmlFor="inapp-address" className="sr-only">
                Rechercher sur Google ou saisir une URL
              </label>
              <div className="relative flex h-10 items-center rounded-full border border-border bg-background pl-7 pr-2 transition-colors focus-within:border-primary/60">
                <Search
                  aria-hidden="true"
                  className="pointer-events-none absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-muted-foreground"
                />
                <input
                  id="inapp-address"
                  type="search"
                  value={address}
                  onChange={(event) => setAddress(event.target.value)}
                  onFocus={(event) => event.currentTarget.select()}
                  placeholder="Rechercher ou URL"
                  enterKeyHint="go"
                  autoComplete="off"
                  autoCapitalize="off"
                  spellCheck={false}
                  className="h-full w-full min-w-0 bg-transparent text-[12.5px] font-medium text-foreground outline-none placeholder:font-normal placeholder:text-muted-foreground"
                />
              </div>
            </form>

            <button
              type="button"
              onClick={goHome}
              aria-label="Accueil Google"
              title="Accueil Google"
              className="grid size-9 shrink-0 place-items-center rounded-full transition-colors hover:bg-surface active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
            >
              <img src="/brand/google-g.svg" alt="" aria-hidden="true" className="size-[17px]" />
            </button>
          </div>

          <div className="h-0.5 overflow-hidden" aria-hidden="true">
            {loading && (
              <div className="h-full w-1/3 rounded-full bg-primary motion-safe:animate-[pr-browser-progress_1.1s_ease-in-out_infinite]" />
            )}
          </div>
        </div>

        <span role="status" className="sr-only">
          {loading ? 'Chargement de la page…' : ''}
        </span>

        <div className="relative min-h-0 flex-1 overflow-hidden">
          {current === null ? (
            <BrowserStartPage onSearch={handleStartSearch} onOpen={pushEntry} visited={visited} />
          ) : blocked ? (
            <BlockedPage url={current} query={searchQuery} onHome={goHome} />
          ) : (
            <iframe
              key={current}
              src={current}
              title={`Page ${hostOf(current)}`}
              onLoad={() => setLoading(false)}
              referrerPolicy="no-referrer"
              sandbox="allow-forms allow-scripts allow-same-origin"
              className="h-full w-full border-0 bg-background"
            />
          )}
        </div>

        <p className="border-t border-border bg-card px-4 py-2 text-center text-[10.5px] leading-snug text-muted-foreground">
          Navigateur intégré PR WORK · aucune sortie vers une autre application.
        </p>
      </div>
    </div>
  )
}

function ToolbarButton({
  label,
  onClick,
  disabled = false,
  children,
}: {
  label: string
  onClick: () => void
  disabled?: boolean
  children: React.ReactNode
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      aria-label={label}
      title={label}
      className="grid size-9 shrink-0 place-items-center rounded-full text-foreground transition-colors hover:bg-surface active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:pointer-events-none disabled:opacity-35"
    >
      {children}
    </button>
  )
}

function BlockedPage({
  url,
  query,
  onHome,
}: {
  url: string
  query: string
  onHome: () => void
}) {
  const host = hostOf(url)

  return (
    <div className="pr-grid-bg pr-scrollbar flex h-full flex-col items-center justify-center overflow-y-auto px-6 py-8 text-center">
      <span
        aria-hidden="true"
        className="grid size-12 shrink-0 place-items-center rounded-2xl border border-border bg-surface text-muted-foreground"
      >
        <Lock className="size-5" />
      </span>
      <p className="mt-4 font-display text-[10.5px] font-semibold uppercase tracking-[0.18em] text-muted-foreground">
        {query ? 'Recherche Google' : 'Aperçu web limité'}
      </p>
      <h2 className="mt-1.5 break-words font-display text-[18px] font-bold leading-tight text-foreground">
        {query ? `« ${query} »` : host}
      </h2>
      <p className="mt-2.5 max-w-[280px] text-[12.5px] leading-relaxed text-muted-foreground">
        {query ? 'Google' : host}{' '}
        refuse de s&apos;afficher dans un cadre web. Dans l&apos;application Android (APK), le
        navigateur intégré ouvre cette page directement, sans quitter l&apos;app.
      </p>
      <code className="mt-3 block max-w-full truncate rounded-full border border-border bg-card px-3 py-1.5 font-mono text-[10.5px] text-muted-foreground">
        {readableUrl(url)}
      </code>
      <button
        type="button"
        onClick={onHome}
        className="mt-5 flex h-11 items-center justify-center gap-2 rounded-xl bg-primary px-5 font-display text-[13.5px] font-bold uppercase tracking-[0.04em] text-primary-foreground transition-transform hover:bg-primary/95 active:scale-[0.99] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
      >
        <Home aria-hidden="true" className="size-4" />
        Accueil Google
      </button>
    </div>
  )
}
