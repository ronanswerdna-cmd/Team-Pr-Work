import { cn } from '@/lib/utils'

const TILE_SIZES = {
  sm: 'size-9 rounded-[11px] text-[15px]',
  md: 'size-10 rounded-xl text-base',
  lg: 'size-16 rounded-[18px] text-2xl',
  xl: 'size-20 rounded-[24px] text-[34px]',
} as const

const WORD_SIZES = {
  sm: 'text-[18px]',
  md: 'text-[19px]',
  lg: 'text-[34px]',
  xl: 'text-[44px]',
} as const

const GAPS = {
  sm: 'gap-2',
  md: 'gap-2',
  lg: 'gap-2.5',
  xl: 'gap-3',
} as const

export type BrandSize = keyof typeof TILE_SIZES

export function BrandMark({
  size = 'md',
  className,
}: {
  size?: BrandSize
  className?: string
}) {
  return (
    <span className={cn('inline-flex shrink-0 items-center', GAPS[size], className)}>
      <span
        className={cn(
          'grid shrink-0 place-items-center bg-primary font-display font-bold leading-none tracking-[-0.05em] text-primary-foreground',
          TILE_SIZES[size],
        )}
      >
        PR
      </span>
      <span
        className={cn(
          'font-display font-bold leading-none tracking-[-0.03em] text-foreground',
          WORD_SIZES[size],
        )}
      >
        TEAM
      </span>
    </span>
  )
}
