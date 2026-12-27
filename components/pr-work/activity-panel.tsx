'use client'

import { useEffect, useRef } from 'react'
import { Activity, CircleCheck, ShieldCheck } from 'lucide-react'
import type { BotStatus, LogEntry } from '@/lib/pr-work/types'
import { cn } from '@/lib/utils'

const LIVE_LABELS: Record<BotStatus, string> = {
  idle: 'En attente',
  running: 'En direct',
  paused: 'En pause',
}

const LIVE_STYLES: Record<BotStatus, { chip: string; dot: string; ping: boolean }> = {
  idle: {
    chip: 'border-border bg-surface text-muted-foreground',
    dot: 'bg-muted-foreground/80',
    ping: false,
  },
  running: {
    chip: 'border-success/30 bg-success/10 text-success',
    dot: 'bg-success',
    ping: true,
  },
  paused: {
    chip: 'border-primary/35 bg-primary/10 text-primary',
    dot: 'bg-primary',
    ping: false,
  },
}

export function ActivityPanel({
  taskCount,
  status,
  logs,
  className,
  style,
}: {
  taskCount: number
  status: BotStatus
  logs: LogEntry[]
  className?: string
  style?: React.CSSProperties
}) {
  const scrollRef = useRef<HTMLDivElement>(null)
  const live = LIVE_STYLES[status]

  useEffect(() => {
    const container = scrollRef.current
    if (!container) return
    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    container.scrollTo({
      top: container.scrollHeight,
      behavior: reduceMotion ? 'auto' : 'smooth',
    })
  }, [logs])

  const taskLabel = taskCount <= 1 ? 'Tâche terminée' : 'Tâches terminées'

  return (
    <section aria-labelledby="activite-titre" className={cn('px-5', className)} style={style}>
      <div className="relative overflow-hidden rounded-[26px] border border-border bg-card">
        <div
          aria-hidden="true"
          className="pr-grid-bg pointer-events-none absolute inset-0 opacity-70 [mask-image:linear-gradient(to_bottom,black,transparent_62%)]"
        />

        <div className="relative px-5 pt-5">
          <div className="flex items-center justify-between gap-3">
            <h2
              id="activite-titre"
              className="font-display text-[11px] font-semibold uppercase tracking-[0.18em] text-muted-foreground"
            >
              Activité en direct
            </h2>
            <span className="inline-flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-muted-foreground/80">
              <Activity aria-hidden="true" className="size-3.5" />
              Temps réel
            </span>
          </div>

          <div
            role="status"
            aria-live="polite"
            aria-atomic="true"
            className="flex flex-col items-center pb-6 pt-5"
          >
            <span
              key={taskCount}
              className="font-display text-[80px] font-bold leading-[0.9] tracking-[-0.04em] text-primary tabular-nums motion-safe:animate-[pr-pop_260ms_ease-out]"
            >
              {taskCount.toLocaleString('fr-FR')}
            </span>
            <p className="mt-2.5 font-display text-[19px] font-semibold leading-none tracking-tight text-foreground">
              {taskLabel}
            </p>
            <p className="mt-3 inline-flex items-center gap-1.5 text-[13px] leading-snug text-muted-foreground">
              <ShieldCheck aria-hidden="true" className="size-4 shrink-0 text-success" />
              Rythme sécurisé : 30s à 55s par tâche
            </p>
          </div>
        </div>

        <div className="relative border-t border-border bg-background/50 px-4 pb-4 pt-3">
          <div className="flex items-center justify-between gap-3 px-1">
            <span className="font-display text-[10.5px] font-semibold uppercase tracking-[0.16em] text-muted-foreground">
              Journal en direct
            </span>
            <span
              className={cn(
                'inline-flex items-center gap-1.5 rounded-full border px-2 py-1 font-display text-[9.5px] font-bold uppercase tracking-[0.12em] leading-none',
                live.chip,
              )}
            >
              <span className="relative flex size-1.5" aria-hidden="true">
                {live.ping && (
                  <span
                    className={cn(
                      'absolute inset-0 rounded-full motion-safe:animate-ping',
                      live.dot,
                    )}
                  />
                )}
                <span className={cn('relative size-1.5 rounded-full', live.dot)} />
              </span>
              {LIVE_LABELS[status]}
            </span>
          </div>

          <div ref={scrollRef} className="pr-scrollbar mt-2.5 h-[120px] overflow-y-auto px-1 pr-2">
            {logs.length === 0 ? (
              <div className="flex h-full flex-col items-center justify-center gap-1 text-center">
                <p className="text-[12.5px] text-muted-foreground">
                  Aucune action pour le moment.
                </p>
                <p className="text-[11.5px] text-muted-foreground/70">
                  {"L'action en cours s'affichera ici."}
                </p>
              </div>
            ) : (
              <ol role="log" aria-live="polite" aria-relevant="additions" className="flex flex-col gap-1.5">
                {logs.map((entry, index) => {
                  const isCurrent = status === 'running' && index === logs.length - 1
                  return (
                    <li
                      key={entry.id}
                      className="flex items-start gap-2 text-[12.5px] leading-[1.45]"
                    >
                      <time className="mt-px shrink-0 font-display text-[11px] font-medium tabular-nums text-muted-foreground/60">
                        {entry.time}
                      </time>
                      <span
                        className={cn(
                          'flex items-start gap-1.5',
                          entry.tone === 'success'
                            ? 'text-success'
                            : isCurrent
                              ? 'font-medium text-foreground'
                              : 'text-muted-foreground',
                        )}
                      >
                        {entry.tone === 'success' ? (
                          <CircleCheck aria-hidden="true" className="mt-[2px] size-3.5 shrink-0" />
                        ) : isCurrent ? (
                          <span
                            aria-hidden="true"
                            className="mt-[6px] size-1.5 shrink-0 rounded-full bg-primary motion-safe:animate-pulse"
                          />
                        ) : null}
                        <span>{entry.message}</span>
                      </span>
                    </li>
                  )
                })}
              </ol>
            )}
          </div>
        </div>
      </div>
    </section>
  )
}
