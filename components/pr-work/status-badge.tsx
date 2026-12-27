import { STATUS_LABELS } from '@/lib/pr-work/platforms'
import type { BotStatus } from '@/lib/pr-work/types'
import { cn } from '@/lib/utils'

const STATUS_STYLES: Record<
  BotStatus,
  { pill: string; dot: string; ping: boolean }
> = {
  idle: {
    pill: 'border-border bg-surface text-muted-foreground',
    dot: 'bg-muted-foreground/80',
    ping: false,
  },
  running: {
    pill: 'border-success/30 bg-success/10 text-success',
    dot: 'bg-success',
    ping: true,
  },
  paused: {
    pill: 'border-primary/35 bg-primary/10 text-primary',
    dot: 'bg-primary',
    ping: false,
  },
}

export function StatusBadge({ status }: { status: BotStatus }) {
  const styles = STATUS_STYLES[status]

  return (
    <span
      role="status"
      aria-live="polite"
      aria-atomic="true"
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-1 font-display text-[11.5px] font-semibold leading-none',
        styles.pill,
      )}
    >
      <span className="relative flex size-1.5" aria-hidden="true">
        {styles.ping && (
          <span
            className={cn(
              'absolute inset-0 rounded-full motion-safe:animate-ping',
              styles.dot,
            )}
          />
        )}
        <span className={cn('relative size-1.5 rounded-full', styles.dot)} />
      </span>
      {STATUS_LABELS[status]}
    </span>
  )
}
