'use client'

import { useState } from 'react'
import { ArrowRight, Search } from 'lucide-react'
import { BROWSER_QUICK_LINKS, resolveBrowserInput } from '@/lib/pr-work/browser'
import { cn } from '@/lib/utils'

const LAUNCHER_LINKS = BROWSER_QUICK_LINKS.filter((link) =>
  ['google', 'instagram', 'prsocial', 'wikipedia'].includes(link.id),
)

export function BrowserLauncher({
  onOpen,
  className,
  style,
}: {
  onOpen: (url?: string) => void
  className?: string
  style?: React.CSSProperties
}) {
  const [value, setValue] = useState('')
  const hasQuery = value.trim().length > 0

  const handleSubmit = (event: React.FormEvent) => {
    event.preventDefault()
    onOpen(resolveBrowserInput(value))
    setValue('')
  }

  return (
    <section aria-labelledby="navigateur-titre" className={cn('px-5', className)} style={style}>
      <div className="rounded-[26px] border border-border bg-card p-4">
        <div className="flex items-center gap-3">
          <span
            aria-hidden="true"
            className="grid size-10 shrink-0 place-items-center rounded-xl border border-border bg-surface"
          >
            <img src="/brand/google-g.svg" alt="" className="size-5" />
          </span>
          <div className="min-w-0 flex-1">
            <h2
              id="navigateur-titre"
              className="font-display text-[15px] font-semibold leading-tight tracking-[-0.01em] text-foreground"
            >
              Navigateur intégré
            </h2>
            <p className="mt-0.5 text-[11.5px] leading-snug text-muted-foreground">
              Google et tous les sites, dans l&apos;app.
            </p>
          </div>
        </div>

        <form role="search" onSubmit={handleSubmit} className="mt-3 flex items-center gap-2">
          <div className="relative min-w-0 flex-1">
            <Search
              aria-hidden="true"
              className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
            />
            <label htmlFor="browser-search" className="sr-only">
              Rechercher sur Google ou saisir une adresse
            </label>
            <input
              id="browser-search"
              type="search"
              value={value}
              onChange={(event) => setValue(event.target.value)}
              placeholder="Rechercher ou URL"
              enterKeyHint="search"
              autoComplete="off"
              className="h-11 w-full rounded-xl border border-border bg-background pl-9 pr-3 text-[13px] text-foreground outline-none transition-colors placeholder:text-muted-foreground/80 focus-visible:border-primary/60 focus-visible:ring-2 focus-visible:ring-primary/25"
            />
          </div>
          <button
            type="submit"
            aria-label={
              hasQuery
                ? 'Rechercher dans le navigateur intégré'
                : 'Ouvrir le navigateur intégré sur Google'
            }
            className="grid size-11 shrink-0 place-items-center rounded-xl bg-primary text-primary-foreground transition-transform hover:bg-primary/95 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
          >
            <ArrowRight aria-hidden="true" className="size-4" />
          </button>
        </form>

        <div className="mt-3 flex flex-wrap items-center gap-1.5">
          {LAUNCHER_LINKS.map((link) => (
            <button
              key={link.id}
              type="button"
              onClick={() => onOpen(link.url)}
              aria-label={`Ouvrir ${link.label} dans le navigateur intégré`}
              className="h-7 rounded-full border border-border bg-surface px-2.5 text-[11px] font-medium text-muted-foreground transition-colors hover:text-foreground active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
            >
              {link.label}
            </button>
          ))}
        </div>
      </div>
    </section>
  )
}
