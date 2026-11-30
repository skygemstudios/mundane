import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Box, Coffee, Container, Cpu, ExternalLink, FolderGit2, HeartPulse, Laptop, Leaf, Link2, Orbit, RefreshCw, Search, Square } from 'lucide-react'
import { useCallback, useLayoutEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { AppKind, LocalApp } from '../api/types'
import { InfoTip } from '../components/InfoTip'
import { Badge, Button, ConfirmButton, EmptyState, ErrorBox, Input, PageHeader, Spinner, cx } from '../components/ui'

type Filter = 'ALL' | 'SPRING_BOOT' | 'REACT'

/** Local processes and Docker containers look different at a glance: colored edge, tint, icon badge and chip. */
const SOURCE = {
  PROCESS: {
    label: 'Local', title: 'Runs directly on this machine', icon: Laptop,
    card: 'border-l-orange-400 bg-gradient-to-br from-orange-500/[0.07] via-transparent to-transparent',
    chip: 'bg-orange-500/12 text-orange-600 dark:text-orange-300 ring-orange-500/25', dot: 'bg-orange-400',
  },
  DOCKER: {
    label: 'Docker', title: 'Runs in a Docker container', icon: Container,
    card: 'border-l-sky-400 bg-gradient-to-br from-sky-500/[0.08] via-transparent to-transparent',
    chip: 'bg-sky-500/12 text-sky-600 dark:text-sky-300 ring-sky-500/25', dot: 'bg-sky-400',
  },
} as const

const KIND: Record<AppKind, { label: string; icon: ReactNode; tone: string }> = {
  SPRING_BOOT: { label: 'Spring Boot', icon: <Leaf className="size-5" />, tone: 'bg-success-soft text-success' },
  REACT: { label: 'React', icon: <Orbit className="size-5" />, tone: 'bg-info-soft text-info' },
  JAVA: { label: 'Java', icon: <Coffee className="size-5" />, tone: 'bg-warning-soft text-warning' },
  NODE: { label: 'Node', icon: <Cpu className="size-5" />, tone: 'bg-surface-2 text-muted' },
  OTHER: { label: 'Other', icon: <Box className="size-5" />, tone: 'bg-surface-2 text-muted' },
}

export function AppsPage() {
  const client = useQueryClient()
  const [all, setAll] = useState(false)
  const [filter, setFilter] = useState<Filter>('ALL')
  const [q, setQ] = useState('')
  const apps = useQuery({ queryKey: ['apps', all], queryFn: () => api.apps(all), refetchInterval: 15000 })
  const stop = useMutation({
    mutationFn: (id: string) => api.stopApp(id),
    onSettled: () => client.invalidateQueries({ queryKey: ['apps'] }),
  })

  const counts = useMemo(() => ({
    spring: apps.data?.filter((a) => a.kind === 'SPRING_BOOT').length ?? 0,
    react: apps.data?.filter((a) => a.kind === 'REACT').length ?? 0,
  }), [apps.data])

  const visible = (apps.data ?? []).filter((a) => filter === 'ALL' || a.kind === filter).filter((a) => {
    if (!q) return true
    const needle = q.toLowerCase()
    return [a.name, a.framework, a.workingDir, a.containerName, a.image, a.projectName, ...a.ports.map(String)]
      .some((x) => x?.toLowerCase().includes(needle))
  })
  const sections = (['SPRING_BOOT', 'REACT', 'JAVA', 'NODE', 'OTHER'] as AppKind[])
    .map((kind) => ({ kind, items: visible.filter((a) => a.kind === kind) }))
    .filter((s) => s.items.length > 0)

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader title="Running apps"
        subtitle={apps.data ? `${counts.spring} Spring Boot and ${counts.react} React applications listening on this machine (local processes and Docker)` : 'Spring Boot and React applications listening on this machine.'}
        actions={<Button icon={<RefreshCw className={cx('size-4', apps.isFetching && 'animate-spin')} />} onClick={() => apps.refetch()}>Scan again</Button>} />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <div className="relative min-w-64 flex-1">
          <Search className="pointer-events-none absolute top-2.5 left-3 size-4 text-muted" />
          <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search by name, port, folder, project or image" className="pl-9" />
        </div>
        <div className="flex rounded-lg border border-line p-0.5" role="group" aria-label="Filter">
          {([['ALL', 'All'], ['SPRING_BOOT', `Spring Boot · ${counts.spring}`], ['REACT', `React · ${counts.react}`]] as const).map(([f, label]) => (
            <button key={f} onClick={() => setFilter(f)} aria-pressed={filter === f}
              className={cx('cursor-pointer rounded-md px-3 py-1.5 text-sm transition', filter === f ? 'bg-accent-soft font-medium text-accent' : 'text-muted hover:text-fg')}>
              {label}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-3 rounded-lg border border-line px-3 py-1.5 text-xs text-muted" aria-label="Legend">
          {(['PROCESS', 'DOCKER'] as const).map((k) => {
            const S = SOURCE[k]
            return <span key={k} className="flex items-center gap-1.5" title={S.title}><span className={cx('h-3.5 w-1 rounded-full', S.dot)} /><S.icon className="size-3.5" />{S.label}</span>
          })}
          <span className="flex items-center gap-1.5 border-l border-line pl-3" title="Hover an app to see what it is connected to"><Link2 className="size-3.5" />hover to see links</span>
        </div>
        <label className="flex items-center gap-2 text-sm text-muted">
          <input type="checkbox" checked={all} onChange={(e) => setAll(e.target.checked)} className="size-4 accent-[var(--accent)]" />
          Show other listeners
        </label>
      </div>

      <ErrorBox error={apps.error ?? stop.error} />
      {apps.isLoading && <Spinner label="Scanning ports…" />}
      {apps.data && visible.length === 0 && (
        <EmptyState icon={<HeartPulse className="size-5" />} title={q ? `Nothing matches "${q}"` : 'No Spring Boot or React apps are running'}>
          Start one from a project, or run it yourself - it shows up here automatically.
        </EmptyState>
      )}

      <ConnectedBoard apps={visible} sections={sections} stopping={stop.isPending ? stop.variables : undefined} onStop={(id) => stop.mutate(id)} />
    </div>
  )
}

interface Edge { from: string; to: string; via: string; live: boolean }
interface Drawn { key: string; d: string; live: boolean; ends: { x: number; y: number }[] }

/** Gap between cards (Tailwind gap-4). Pipes only run inside these gaps. */
const GAP = 16

/** A polyline with rounded bends, like a pipe. */
function pipePath(points: { x: number; y: number }[], radius = 10) {
  const pts = points.filter((p, i) => i === 0 || p.x !== points[i - 1].x || p.y !== points[i - 1].y)
  let d = `M ${pts[0].x} ${pts[0].y}`
  for (let i = 1; i < pts.length - 1; i++) {
    const prev = pts[i - 1]
    const cur = pts[i]
    const next = pts[i + 1]
    const r = Math.min(radius, Math.hypot(cur.x - prev.x, cur.y - prev.y) / 2, Math.hypot(next.x - cur.x, next.y - cur.y) / 2)
    const inX = cur.x - Math.sign(cur.x - prev.x) * r
    const inY = cur.y - Math.sign(cur.y - prev.y) * r
    const outX = cur.x + Math.sign(next.x - cur.x) * r
    const outY = cur.y + Math.sign(next.y - cur.y) * r
    d += ` L ${inX} ${inY} Q ${cur.x} ${cur.y} ${outX} ${outY}`
  }
  const last = pts[pts.length - 1]
  return `${d} L ${last.x} ${last.y}`
}

/**
 * The app cards, plus a layer that draws lines between connected apps while one is hovered:
 * solid = an open connection right now, dashed = configured (proxy, env, config file). Arrows point to the app being called.
 */
function ConnectedBoard({ apps, sections, stopping, onStop }: {
  apps: LocalApp[]
  sections: { kind: AppKind; items: LocalApp[] }[]
  stopping?: string
  onStop: (id: string) => void
}) {
  const board = useRef<HTMLDivElement>(null)
  const cards = useRef(new Map<string, HTMLElement>())
  const [hovered, setHovered] = useState<string>()
  const [drawn, setDrawn] = useState<Drawn[]>([])
  const byId = useMemo(() => new Map(apps.map((a) => [a.id, a])), [apps])

  const edges = useMemo<Edge[]>(() => apps.flatMap((a) => (a.links ?? [])
    .filter((l) => byId.has(l.targetId))
    .map((l) => ({ from: a.id, to: l.targetId, via: l.via, live: l.live }))), [apps, byId])
  const neighbours = useMemo(() => {
    const m = new Map<string, Set<string>>()
    for (const e of edges) {
      if (!m.has(e.from)) m.set(e.from, new Set())
      if (!m.has(e.to)) m.set(e.to, new Set())
      m.get(e.from)!.add(e.to)
      m.get(e.to)!.add(e.from)
    }
    return m
  }, [edges])

  const layout = useCallback(() => {
    const root = board.current
    if (!root || !hovered) return setDrawn([])
    const base = root.getBoundingClientRect()
    const rect = (id: string) => {
      const r = cards.current.get(id)?.getBoundingClientRect()
      return r && { x: r.left - base.left, y: r.top - base.top, w: r.width, h: r.height }
    }
    const out: Drawn[] = []
    const mine = edges.filter((e) => e.from === hovered || e.to === hovered)
    mine.forEach((e, i) => {
      const a = rect(e.from)
      const b = rect(e.to)
      if (!a || !b) return
      // spread several pipes of the hovered card so they do not sit on top of each other
      const spread = (i - (mine.length - 1) / 2) * 5
      const sameColumn = Math.abs(a.x - b.x) < 2
      const rightA = sameColumn || b.x > a.x
      const rightB = sameColumn || b.x < a.x
      const ax = rightA ? a.x + a.w : a.x
      const bx = rightB ? b.x + b.w : b.x
      const ay = a.y + a.h / 2 + spread * 2
      const by = b.y + b.h / 2 + spread * 2
      // vertical channels: the gap next to the side each pipe leaves / enters from
      const ca = (rightA ? a.x + a.w + GAP / 2 : a.x - GAP / 2) + spread
      const cb = (rightB ? b.x + b.w + GAP / 2 : b.x - GAP / 2) + spread
      let points
      if (Math.abs(ca - cb) < 1) {
        points = [{ x: ax, y: ay }, { x: ca, y: ay }, { x: ca, y: by }, { x: bx, y: by }]
      } else {
        // horizontal lane: the gap between rows next to the target (the row gap is free across every column)
        const lane = (Math.abs(a.y - b.y) < 2 ? a.y + a.h + GAP / 2 : a.y < b.y ? b.y - GAP / 2 : b.y + b.h + GAP / 2) + spread
        points = [{ x: ax, y: ay }, { x: ca, y: ay }, { x: ca, y: lane }, { x: cb, y: lane }, { x: cb, y: by }, { x: bx, y: by }]
      }
      out.push({ key: `${e.from}>${e.to}>${i}`, live: e.live, d: pipePath(points), ends: [points[0], points[points.length - 1]] })
    })
    setDrawn(out)
  }, [edges, hovered])

  useLayoutEffect(() => {
    layout()
    window.addEventListener('resize', layout)
    return () => window.removeEventListener('resize', layout)
  }, [layout])

  const related = hovered ? neighbours.get(hovered) : undefined
  return (
    <div ref={board} className="relative space-y-8">
      {sections.map((section) => (
        <section key={section.kind}>
          <h2 className="mb-3 flex items-center gap-2 text-sm font-semibold">
            {KIND[section.kind].label}<span className="text-muted">{section.items.length}</span>
          </h2>
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {section.items.map((app) => (
              <AppCard key={app.id} app={app}
                cardRef={(el) => { if (el) cards.current.set(app.id, el); else cards.current.delete(app.id) }}
                onHover={(on) => setHovered(on ? app.id : undefined)}
                emphasis={!hovered ? 'none' : hovered === app.id ? 'self' : related?.has(app.id) ? 'linked' : 'dim'}
                note={(() => {
                  if (!hovered || hovered === app.id) return undefined
                  const out = edges.find((e) => e.from === app.id && e.to === hovered)
                  const into = edges.find((e) => e.from === hovered && e.to === app.id)
                  const name = byId.get(hovered)?.name ?? hovered
                  if (into) return `← called by ${name} · ${into.via}${into.live ? ' · live' : ''}`
                  if (out) return `→ calls ${name} · ${out.via}${out.live ? ' · live' : ''}`
                  return undefined
                })()}
                connections={[...(neighbours.get(app.id) ?? [])].map((id) => {
                  const out = edges.find((e) => e.from === app.id && e.to === id)
                  const into = edges.find((e) => e.to === app.id && e.from === id)
                  return { name: byId.get(id)?.name ?? id, out: !!out, via: (out ?? into)!.via }
                })}
                stopping={stopping === app.id} onStop={() => onStop(app.id)} />
            ))}
          </div>
        </section>
      ))}

      {drawn.length > 0 && (
        <svg className="pointer-events-none absolute inset-0 z-20 h-full w-full overflow-visible opacity-50" aria-hidden="true">
          {drawn.map((l) => (
            <g key={l.key}>
              {/* the pipe: a wide tube with a thin core; the core flows for configured links and is solid for live ones */}
              <path d={l.d} fill="none" stroke="var(--accent)" strokeWidth={6} strokeLinecap="round" strokeLinejoin="round" opacity={0.45} />
              <path d={l.d} fill="none" stroke="var(--accent)" strokeWidth={2} strokeLinecap="round" strokeLinejoin="round"
                strokeDasharray={l.live ? undefined : '6 6'} className={l.live ? undefined : 'app-link-flow'} />
              {l.ends.map((p, i) => <circle key={i} cx={p.x} cy={p.y} r={4} fill="var(--accent)" />)}
            </g>
          ))}
        </svg>
      )}
    </div>
  )
}

function AppCard({ app, onStop, stopping, cardRef, onHover, emphasis, connections, note }: {
  app: LocalApp
  onStop: () => void
  stopping: boolean
  cardRef: (el: HTMLElement | null) => void
  onHover: (on: boolean) => void
  emphasis: 'none' | 'self' | 'linked' | 'dim'
  connections: { name: string; out: boolean; via: string }[]
  /** how this card relates to the hovered one */
  note?: string
}) {
  const kind = KIND[app.kind]
  const source = SOURCE[app.source === 'DOCKER' ? 'DOCKER' : 'PROCESS']
  return (
    <div ref={cardRef} onMouseEnter={() => onHover(true)} onMouseLeave={() => onHover(false)}
      onFocus={() => onHover(true)} onBlur={() => onHover(false)}
      className={cx('relative flex flex-col rounded-xl border border-l-4 border-line bg-surface p-4 transition duration-150', source.card,
        emphasis === 'self' && 'shadow-lg ring-2 ring-accent',
        emphasis === 'linked' && 'ring-2 ring-accent/50',
        emphasis === 'dim' && 'opacity-35')}>
      <div className="flex items-start gap-3">
        <div className="relative">
          <div className={cx('grid size-10 shrink-0 place-items-center rounded-lg', kind.tone)}>{kind.icon}</div>
          <span title={source.title}
            className={cx('absolute -right-1.5 -bottom-1.5 grid size-5 place-items-center rounded-full ring-2 ring-surface', source.dot, 'text-white')}>
            <source.icon className="size-3" />
          </span>
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-1.5">
            <span className="truncate font-semibold" title={app.name}>{app.name}</span>
            {app.self && <Badge tone="accent">this is Mundane</Badge>}
          </div>
          <div className="truncate text-xs text-muted">{app.framework ?? kind.label}</div>
        </div>
        <InfoTip>
          <dl className="space-y-1.5">
            <Detail label={app.source === 'DOCKER' ? 'Container' : 'Process'} value={app.source === 'DOCKER' ? app.containerName : `pid ${app.pid}`} />
            {app.image && <Detail label="Image" value={app.image} />}
            {app.workingDir && <Detail label="Folder" value={app.workingDir} mono />}
            {app.command && <Detail label="Command" value={app.command} mono />}
          </dl>
        </InfoTip>
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-1.5">
        <span title={source.title} className={cx('flex items-center gap-1 rounded-md px-1.5 py-0.5 text-xs font-medium ring-1', source.chip)}>
          <source.icon className="size-3.5" />{source.label}
        </span>
        {app.health && <Badge tone={app.health === 'UP' ? 'success' : 'danger'}><HeartPulse className="size-3" />{app.health}</Badge>}
        {connections.length > 0 && (
          <span className="flex items-center gap-1 rounded-md bg-accent-soft px-1.5 py-0.5 text-xs text-accent"
            title={connections.map((c) => `${c.out ? '→' : '←'} ${c.name} (${c.via})`).join('\n')}>
            <Link2 className="size-3.5" />{connections.length} linked
          </span>
        )}
        {app.uptime && <span className="text-xs text-muted">up {app.uptime}</span>}
      </div>

      {note && (
        <div className="mt-2 flex items-center gap-1.5 rounded-md bg-accent-soft px-2 py-1 text-xs text-accent">
          <Link2 className="size-3.5 shrink-0" /><span className="truncate" title={note}>{note}</span>
        </div>
      )}

      <div className="mt-3 flex flex-wrap gap-1.5">
        {app.ports.map((p) => (
          <a key={p} href={`http://localhost:${p}`} target="_blank" rel="noreferrer"
            className="flex items-center gap-1 rounded-lg border border-line bg-surface px-2 py-1 font-mono text-xs hover:border-accent hover:text-accent">
            :{p}<ExternalLink className="size-3" />
          </a>
        ))}
      </div>

      {(app.workingDir || app.projectName) && (
        <div className="mt-3 space-y-1 text-xs">
          {app.projectName && (
            <Link to={`/projects/${app.projectId}`} className="flex items-center gap-1 text-accent hover:underline">
              <FolderGit2 className="size-3.5" />Project {app.projectName}
            </Link>
          )}
          {app.workingDir && <div className="truncate font-mono text-[11px] text-muted" title={app.workingDir}>{app.workingDir}</div>}
        </div>
      )}

      <div className="mt-auto flex items-center justify-end gap-1.5 pt-4">
        {app.source === 'DOCKER' && <Link to="/containers"><Button size="sm" variant="ghost">Container</Button></Link>}
        {app.url && <a href={app.url} target="_blank" rel="noreferrer"><Button size="sm" icon={<ExternalLink className="size-3.5" />}>Open</Button></a>}
        {app.stoppable && (
          <ConfirmButton icon={<Square className="size-3.5" />} loading={stopping} confirmLabel={`Stop ${app.name}?`} onConfirm={onStop}>Stop</ConfirmButton>
        )}
      </div>
    </div>
  )
}

function Detail({ label, value, mono }: { label: string; value: string | null; mono?: boolean }) {
  return (
    <div>
      <dt className="text-muted">{label}</dt>
      <dd className={cx('break-all', mono && 'font-mono text-[11px]')}>{value ?? '–'}</dd>
    </div>
  )
}
