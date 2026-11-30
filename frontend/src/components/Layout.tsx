import { useQuery } from '@tanstack/react-query'
import { Container, FolderGit2, PlayCircle, Radar, Workflow, FileCode2 } from 'lucide-react'
import type { ReactNode } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { api } from '../api/client'
import { MundaneLogo } from './MundaneLogo'
import { cx } from './ui'

const nav: { to: string; label: string; icon: ReactNode; soon?: string }[] = [
  { to: '/', label: 'Projects', icon: <FolderGit2 className="size-4" /> },
  { to: '/apps', label: 'Running apps', icon: <Radar className="size-4" /> },
  { to: '/pipelines', label: 'Pipelines', icon: <Workflow className="size-4" /> },
  { to: '/templates', label: 'Templates', icon: <FileCode2 className="size-4" /> },
  { to: '/runs', label: 'Runs', icon: <PlayCircle className="size-4" /> },
  { to: '/containers', label: 'Containers', icon: <Container className="size-4" /> },
]

export function Layout() {
  const location = useLocation()
  const health = useQuery({ queryKey: ['health'], queryFn: api.health, refetchInterval: 15000, retry: false })
  return (
    <div className="flex h-full">
      <aside className="flex w-72 shrink-0 flex-col border-r border-line bg-surface">
        <div className="flex items-center gap-3 px-6 py-5">
          <div className="grid size-9 place-items-center rounded-lg bg-accent text-accent-fg shadow-sm">
            <MundaneLogo className="size-6" />
          </div>
          <div className="text-base font-semibold tracking-tight">Mundane</div>
          <span
            title={health.data ? `Backend connected · ${health.data.version}` : 'Backend offline'}
            className={cx('ml-auto size-2.5 rounded-full', health.data ? 'bg-success shadow-[0_0_0_3px_var(--success-soft)]' : 'bg-danger shadow-[0_0_0_3px_var(--danger-soft)]')}
          />
        </div>
        <nav className="flex-1 space-y-0.5 px-4">
          {nav.map((item) =>
            item.soon ? (
              <div key={item.to} className="flex cursor-not-allowed items-center gap-2.5 rounded-lg px-3 py-2 text-sm text-muted/60">
                {item.icon}
                {item.label}
                <span className="ml-auto rounded bg-surface-2 px-1.5 py-0.5 text-[10px]">{item.soon}</span>
              </div>
            ) : (
              <NavLink key={item.to} to={item.to} end={false}
                className={({ isActive }) => {
                  const active = item.to === '/' ? location.pathname === '/' || location.pathname.startsWith('/projects') : isActive
                  return cx('flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm transition',
                    active ? 'bg-accent-soft font-medium text-accent' : 'text-muted hover:bg-surface-2 hover:text-fg')
                }}>
                {item.icon}
                {item.label}
              </NavLink>
            ),
          )}
        </nav>
      </aside>
      <main className="min-w-0 flex-1 overflow-y-auto">
        <Outlet />
      </main>
    </div>
  )
}
