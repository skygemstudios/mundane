/** The Mundane mark: an "M" drawn as one continuous line. Same shape as public/favicon.svg. */
export function MundaneLogo({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
      <path d="M8 23V10l8 8.5L24 10v13" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}
