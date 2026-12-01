import { useId } from 'react'

/** The wave: one continuous line forming a lowercase "m" - the steady, everyday rhythm of deploying. */
export const MUNDANE_WAVE = 'M4 22c3 0 3-12 6-12s3 12 6 12 3-12 6-12 3 12 6 12'

/**
 * The Mundane mark ("Wave m"): a smooth wave that reads as a lowercase "m", drawn with a gradient.
 * Same drawing as public/favicon.svg.
 *
 * Colours come from theme tokens so themes can restyle it: --logo-accent (start of the wave) and --logo-accent-2 (end).
 */
export function MundaneLogo({ className, title }: { className?: string; title?: string }) {
  const gradient = `mundane-wave-${useId().replace(/:/g, '')}`
  return (
    <svg viewBox="0 0 32 32" className={className} role={title ? 'img' : undefined} aria-hidden={title ? undefined : true}>
      {title && <title>{title}</title>}
      <defs>
        <linearGradient id={gradient} x1="4" y1="28" x2="28" y2="4" gradientUnits="userSpaceOnUse">
          <stop offset="0" style={{ stopColor: 'var(--logo-accent, currentColor)' }} />
          <stop offset="1" style={{ stopColor: 'var(--logo-accent-2, currentColor)' }} />
        </linearGradient>
      </defs>
      <path d={MUNDANE_WAVE} fill="none" stroke={`url(#${gradient})`} strokeWidth="3.8" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}
