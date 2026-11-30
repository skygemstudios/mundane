import { LayoutGrid, List } from 'lucide-react'
import { useEffect, useState } from 'react'
import { cx } from './ui'

export type ViewMode = 'boxes' | 'list'

/** Boxes / list preference, remembered per page in the browser (falls back to the default when storage is unavailable). */
export function useViewMode(key: string, fallback: ViewMode = 'boxes'): [ViewMode, (v: ViewMode) => void] {
  const storageKey = `mundane.view.${key}`
  const [view, setView] = useState<ViewMode>(() => {
    try {
      const saved = localStorage.getItem(storageKey)
      return saved === 'boxes' || saved === 'list' ? saved : fallback
    } catch {
      return fallback
    }
  })
  useEffect(() => {
    try {
      localStorage.setItem(storageKey, view)
    } catch {
      // storage unavailable - the choice is just not remembered
    }
  }, [storageKey, view])
  return [view, setView]
}

export function ViewToggle({ value, onChange, size = 'md' }: { value: ViewMode; onChange: (v: ViewMode) => void; size?: 'sm' | 'md' }) {
  const options = [
    { id: 'boxes' as const, label: 'Boxes', icon: <LayoutGrid className={size === 'sm' ? 'size-3.5' : 'size-4'} /> },
    { id: 'list' as const, label: 'List', icon: <List className={size === 'sm' ? 'size-3.5' : 'size-4'} /> },
  ]
  return (
    <div className="flex rounded-lg border border-line p-0.5" role="group" aria-label="View">
      {options.map((o) => (
        <button key={o.id} onClick={() => onChange(o.id)} aria-pressed={value === o.id} title={`${o.label} view`}
          className={cx('flex cursor-pointer items-center gap-1.5 rounded-md transition',
            size === 'sm' ? 'px-2 py-1 text-xs' : 'px-3 py-1.5 text-sm',
            value === o.id ? 'bg-accent-soft font-medium text-accent' : 'text-muted hover:text-fg')}>
          {o.icon}{o.label}
        </button>
      ))}
    </div>
  )
}
