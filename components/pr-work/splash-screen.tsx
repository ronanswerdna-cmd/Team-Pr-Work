'use client'

import { useEffect, useRef, useState } from 'react'
import { BrandMark } from './brand'

const SPLASH_DURATION_MS = 2000
const SPLASH_FADE_MS = 420

export function SplashScreen({ onDone }: { onDone: () => void }) {
  const [leaving, setLeaving] = useState(false)
  const onDoneRef = useRef(onDone)
  onDoneRef.current = onDone

  useEffect(() => {
    const fadeTimer = window.setTimeout(() => setLeaving(true), SPLASH_DURATION_MS)
    const doneTimer = window.setTimeout(
      () => onDoneRef.current(),
      SPLASH_DURATION_MS + SPLASH_FADE_MS,
    )

    return () => {
      window.clearTimeout(fadeTimer)
      window.clearTimeout(doneTimer)
    }
  }, [])

  return (
    <div
      role="status"
      aria-label="Chargement de PR WORK AUTOMATION"
      className={`fixed inset-0 z-50 flex items-center justify-center bg-background pb-16 transition-opacity duration-[420ms] ease-out ${
        leaving ? 'pointer-events-none opacity-0' : 'opacity-100'
      }`}
    >
      <div className="flex flex-col items-center">
        <BrandMark size="xl" />
        <p className="mt-5 font-display text-[11px] font-semibold uppercase tracking-[0.34em] text-muted-foreground">
          Work Automation
        </p>
        <div
          aria-hidden="true"
          className="relative mt-10 h-1.5 w-56 overflow-hidden rounded-full bg-white/[0.07]"
        >
          <span className="pr-loader-fill block h-full w-full rounded-full bg-primary" />
          <span className="pr-loader-sheen absolute inset-y-0 left-0 w-1/2 rounded-full bg-gradient-to-r from-transparent via-white/45 to-transparent" />
        </div>
        <span className="sr-only">Chargement en cours</span>
      </div>
    </div>
  )
}
