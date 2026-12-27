'use client'

import { Play, Square } from 'lucide-react'
import type { BotStatus } from '@/lib/pr-work/types'
import { cn } from '@/lib/utils'

export function BotControl({
  ready,
  status,
  onToggle,
  reveal = false,
}: {
  ready: boolean
  status: BotStatus
  onToggle: () => void
  reveal?: boolean
}) {
  const running = status === 'running'
  const locked = !running && !ready
  const hintId = 'bot-control-hint'

  return (
    <div className="fixed inset-x-0 bottom-0 z-30">
      <div className="mx-auto w-full max-w-[430px] bg-gradient-to-t from-background via-background/95 to-transparent px-5 pb-[max(env(safe-area-inset-bottom),1.1rem)] pt-7">
        <div
          className={cn('pointer-events-auto', reveal && 'pr-reveal')}
          style={reveal ? { animationDelay: '260ms' } : undefined}
        >
          {locked && (
            <p
              id={hintId}
              className="mb-2.5 text-center text-[12px] leading-snug text-muted-foreground"
            >
              Connectez vos 2 comptes pour démarrer le bot.
            </p>
          )}
          <button
            type="button"
            onClick={onToggle}
            disabled={locked}
            aria-describedby={locked ? hintId : undefined}
            className={cn(
              'flex h-[60px] w-full items-center justify-center gap-2.5 rounded-2xl font-display text-[17px] font-bold uppercase tracking-[0.06em] transition-[background-color,color,transform,box-shadow] duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary',
              running
                ? 'bg-danger text-white shadow-[0_16px_38px_-16px_rgba(220,38,38,0.85)] hover:bg-danger/90 active:scale-[0.985]'
                : ready
                  ? 'bg-primary text-primary-foreground shadow-[0_16px_38px_-14px_rgba(255,87,34,0.8)] hover:bg-primary/95 active:scale-[0.985]'
                  : 'border border-border bg-surface text-muted-foreground',
            )}
          >
            {running ? (
              <>
                <Square aria-hidden="true" className="size-[17px] fill-current" />
                <span>Arrêter le bot</span>
              </>
            ) : (
              <>
                <Play aria-hidden="true" className="size-[19px] fill-current" />
                <span>Démarrer le bot</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  )
}
