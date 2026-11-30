import { Info } from 'lucide-react'
import type { ReactNode } from 'react'
import { cx } from './ui'

/** Small "i" icon that reveals extra information on hover / keyboard focus - keeps forms uncluttered. */
export function InfoTip({ children, className, align = 'right' }: { children: ReactNode; className?: string; align?: 'left' | 'right' }) {
  return (
    <span tabIndex={0} className={cx('group relative inline-flex cursor-help items-center text-muted outline-none hover:text-fg focus:text-fg', className)}>
      <Info className="size-3.5" />
      <span role="tooltip"
        className={cx('pointer-events-none invisible absolute top-full z-30 mt-1.5 w-72 rounded-lg border border-line bg-surface p-3 text-left text-xs font-normal text-fg opacity-0 shadow-xl transition group-hover:visible group-hover:opacity-100 group-focus:visible group-focus:opacity-100',
          align === 'right' ? 'right-0' : 'left-0')}>
        {children}
      </span>
    </span>
  )
}
