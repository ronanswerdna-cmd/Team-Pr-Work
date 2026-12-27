'use client'

import { ChevronRight } from 'lucide-react'
import type { PlatformConfig } from '@/lib/pr-work/platforms'
import { cn } from '@/lib/utils'
import { PlatformGlyph } from './platform-glyph'

export function ConnectionCard({
  platform,
  connected,
  onConnect,
  className,
  style,
}: {
  platform: PlatformConfig
  connected: boolean
  onConnect: (platformId: PlatformConfig['id']) => void
  className?: string
  style?: React.CSSProperties
}) {
  return (
    <button
      type="button"
      onClick={() => onConnect(platform.id)}
      aria-label={`${platform.step}. Connecter ${platform.name} — ${
        connected ? 'connecté' : 'non connecté'
      }. Ouvrir la connexion`}
      style={style}
      className={cn(
        'group flex w-full items-center gap-3.5 rounded-2xl border bg-card p-4 text-left transition-[transform,border-color,background-color] duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary active:scale-[0.985]',
        connected
          ? 'border-success/25'
          : 'border-border hover:border-white/15 active:border-white/20',
        className,
      )}
    >
      <span
        aria-hidden="true"
        className={cn(
          'grid size-11 shrink-0 place-items-center rounded-xl border transition-colors duration-200',
          connected
            ? 'border-success/25 bg-success/10 text-success'
            : 'border-border bg-surface text-foreground/80',
        )}
      >
        <PlatformGlyph platform={platform.id} className="size-[22px]" />
      </span>

      <span className="flex min-w-0 flex-1 flex-col items-start gap-1.5">
        <span className="font-display text-[16px] font-semibold leading-tight tracking-[-0.01em] text-foreground">
          <span className="mr-1 tabular-nums text-muted-foreground">{platform.step}.</span>{' '}
          Connecter {platform.name}
        </span>
        <span
          className={cn(
            'inline-flex items-center gap-1.5 rounded-full border px-2 py-[3px] text-[11px] font-semibold leading-none',
            connected
              ? 'border-success/25 bg-success/10 text-success'
              : 'border-danger/25 bg-danger/10 text-danger-soft',
          )}
        >
          <span
            aria-hidden="true"
            className={cn(
              'size-1.5 rounded-full',
              connected ? 'bg-success' : 'bg-danger-soft',
            )}
          />
          {connected ? 'Connecté' : 'Non connecté'}
        </span>
      </span>

      <ChevronRight
        aria-hidden="true"
        className="size-5 shrink-0 text-muted-foreground/70 transition-transform duration-200 group-hover:translate-x-0.5 group-active:translate-x-0.5"
      />
    </button>
  )
}
