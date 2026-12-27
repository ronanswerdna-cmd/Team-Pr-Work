'use client'

import { useState } from 'react'
import { ArrowRight, AtSign, BookOpen, Mail, Play, Search } from 'lucide-react'
import {
  BROWSER_QUICK_LINKS,
  isGoogleHome,
  readableUrl,
  type QuickLink,
} from '@/lib/pr-work/browser'
import { PlatformGlyph } from './platform-glyph'

function QuickLinkGlyph({ id }: { id: QuickLink['id'] }) {
  if (id === 'google') {
    return <img src="/brand/google-g.svg" alt="" aria-hidden="true" className="size-[18px]" />
  }
  if (id === 'instagram') {
    return <PlatformGlyph platform="instagram" className="size-[17px]" />
  }
  if (id === 'prsocial') {
    return <AtSign aria-hidden="true" strokeWidth={2.4} className="size-[18px]" />
  }
  if (id === 'youtube') {
    return <Play aria-hidden="true" fill="currentColor" className="size-[18px]" />
  }
  if (id === 'gmail') {
    return <Mail aria-hidden="true" className="size-[18px]" />
  }
  return <BookOpen aria-hidden="true" className="size-[18px]" />
}

export function BrowserStartPage({
  onSearch,
  onOpen,
  visited,
}: {
  onSearch: (query: string) => void
  onOpen: (url: string) => void
  visited: string[]
}) {
  const [query, setQuery] = useState('')

  const handleSubmit = (event: React.FormEvent) => {
    event.preventDefault()
    const text = query.trim()
    if (!text) return
    onSearch(text)
    setQuery('')
  }

  return (
    <div className="pr-scrollbar flex h-full flex-col overflow-y-auto px-4 pb-5 pt-7">
      <div className="flex flex-col items-center">
        <img src="/brand/google-wordmark.svg" alt="Google" className="h-[26px] w-auto" />
        <form
          role="search"
          onSubmit={handleSubmit}
          className="mt-5 flex h-12 w-full items-center gap-2 rounded-full border border-border bg-card pl-4 pr-1.5 transition-colors focus-within:border-primary/60"
        >
          <Search aria-hidden="true" className="size-4 shrink-0 text-muted-foreground" />
          <label htmlFor="google-start-search" className="sr-only">
            Rechercher sur Google
          </label>
          <input
            id="google-start-search"
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Rechercher sur Google"
            enterKeyHint="search"
            autoComplete="off"
            className="h-full min-w-0 flex-1 bg-transparent text-[13.5px] text-foreground outline-none placeholder:text-muted-foreground"
          />
          <button
            type="submit"
            aria-label="Rechercher sur Google"
            disabled={!query.trim()}
            className="grid size-9 shrink-0 place-items-center rounded-full bg-primary text-primary-foreground transition-opacity focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary disabled:opacity-35"
          >
            <ArrowRight aria-hidden="true" className="size-4" />
          </button>
        </form>
        <p className="mt-2.5 text-center text-[10.5px] text-muted-foreground">
          Recherche Google · navigation dans l&apos;application
        </p>
      </div>

      <ul className="mt-6 grid grid-cols-3 gap-2">
        {BROWSER_QUICK_LINKS.map((link) => (
          <li key={link.id} className="min-w-0">
            <button
              type="button"
              onClick={() => onOpen(link.url)}
              aria-label={`Ouvrir ${link.label}`}
              className="flex w-full flex-col items-center gap-2 rounded-2xl border border-border bg-card px-1.5 py-3 transition-colors hover:border-white/15 active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
            >
              <span
                aria-hidden="true"
                className="grid size-9 place-items-center rounded-full bg-surface text-foreground"
              >
                <QuickLinkGlyph id={link.id} />
              </span>
              <span className="max-w-full truncate text-[11px] font-medium leading-none text-foreground/90">
                {link.label}
              </span>
            </button>
          </li>
        ))}
      </ul>

      {visited.length > 0 && (
        <div className="mt-5">
          <p className="font-display text-[10.5px] font-semibold uppercase tracking-[0.16em] text-muted-foreground">
            Pages visitées
          </p>
          <ul className="mt-2 flex flex-col gap-1.5">
            {visited
              .filter((url) => !isGoogleHome(url))
              .map((url) => (
                <li key={url} className="min-w-0">
                  <button
                    type="button"
                    onClick={() => onOpen(url)}
                    className="flex h-9 w-full items-center rounded-full border border-border bg-card px-3.5 text-left text-[11.5px] font-medium text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
                  >
                    <span className="truncate">{readableUrl(url)}</span>
                  </button>
                </li>
              ))}
          </ul>
        </div>
      )}
    </div>
  )
}
