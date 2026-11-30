import { useEffect, type ReactNode } from 'react'
import { cx } from './ui'

/**
 * Side panel that slides in from the right. Clicking outside it or pressing Esc closes it.
 * Content stays mounted while closing so the slide-out animation has something to show.
 */
export function Blade({ open, onClose, children, width = 'w-[420px]' }: { open: boolean; onClose: () => void; children: ReactNode; width?: string }) {
  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose() }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open, onClose])
  return (
    <>
      <div onMouseDown={onClose} aria-hidden
        className={cx('fixed inset-0 z-40 bg-black/25 transition-opacity duration-200', open ? 'opacity-100' : 'pointer-events-none opacity-0')} />
      <aside role="dialog" aria-modal="true"
        className={cx('fixed top-0 right-0 z-50 flex h-full max-w-[92vw] flex-col border-l border-line bg-surface shadow-2xl transition-transform duration-200 ease-out',
          width, open ? 'translate-x-0' : 'translate-x-full')}>
        {children}
      </aside>
    </>
  )
}

/** "5m ago", "3h ago", "2d ago". */
export function timeAgo(iso: string | null | undefined) {
  if (!iso) return null
  const s = Math.max(0, (Date.now() - new Date(iso).getTime()) / 1000)
  if (s < 60) return 'just now'
  if (s < 3600) return `${Math.floor(s / 60)}m ago`
  if (s < 86400) return `${Math.floor(s / 3600)}h ago`
  return `${Math.floor(s / 86400)}d ago`
}
