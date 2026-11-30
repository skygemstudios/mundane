import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChevronDown, ChevronRight, Container, ExternalLink, Info, Layers, Play, RefreshCw, RotateCw, ScrollText, Search, Square, Trash2 } from 'lucide-react'
import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import type { ContainerInfo } from '../api/types'
import { LogConsole, type LogLine } from '../components/LogConsole'
import { ViewToggle, useViewMode } from '../components/ViewToggle'
import { Badge, Button, Card, ConfirmButton, EmptyState, ErrorBox, Input, Modal, PageHeader, Spinner, cx } from '../components/ui'

type Action = 'start' | 'stop' | 'restart' | 'remove'

interface Group {
  key: string
  title: string
  compose: boolean
  containers: ContainerInfo[]
  running: number
}

/** Containers of the same docker compose project form one application; others stand alone. */
function groupContainers(containers: ContainerInfo[]): Group[] {
  const map = new Map<string, Group>()
  for (const c of containers) {
    const key = c.composeProject ? `compose:${c.composeProject}` : `single:${c.name}`
    const g = map.get(key) ?? { key, title: c.composeProject ?? c.name, compose: !!c.composeProject, containers: [], running: 0 }
    g.containers.push(c)
    if (c.state === 'running') g.running++
    map.set(key, g)
  }
  return [...map.values()]
    .map((g) => ({ ...g, containers: g.containers.sort((a, b) => (a.composeService ?? a.name).localeCompare(b.composeService ?? b.name)) }))
    .sort((a, b) => Number(b.running > 0) - Number(a.running > 0) || a.title.localeCompare(b.title))
}

/** Published host ports, e.g. "0.0.0.0:8080->8080/tcp, [::]:8080->8080/tcp" -> [8080]. */
function hostPorts(ports: string): number[] {
  const found = new Set<number>()
  for (const m of ports.matchAll(/:(\d+)->/g)) found.add(Number(m[1]))
  return [...found]
}

function matches(g: Group, q: string) {
  if (!q) return true
  const needle = q.toLowerCase()
  return g.title.toLowerCase().includes(needle) || g.containers.some((c) =>
    [c.name, c.image, c.composeService ?? '', c.ports, c.state].some((x) => x.toLowerCase().includes(needle)))
}

const stateTone = (state: string) => (state === 'running' ? 'success' : state === 'exited' || state === 'dead' ? 'neutral' : 'warning')

export function ContainersPage() {
  const client = useQueryClient()
  const status = useQuery({ queryKey: ['docker-status'], queryFn: api.dockerStatus, refetchInterval: 10000 })
  const up = status.data?.available ?? false
  const containers = useQuery({ queryKey: ['containers'], queryFn: api.containers, enabled: up, refetchInterval: 5000 })
  const images = useQuery({ queryKey: ['images'], queryFn: api.images, enabled: up })
  const [view, setView] = useViewMode('containers')
  const [q, setQ] = useState('')
  const [openGroup, setOpenGroup] = useState<string>()
  const [openContainer, setOpenContainer] = useState<string>()
  const [showImages, setShowImages] = useState(false)

  const refresh = () => {
    client.invalidateQueries({ queryKey: ['containers'] })
    client.invalidateQueries({ queryKey: ['images'] })
  }
  const action = useMutation({
    mutationFn: async ({ ids, a }: { ids: string[]; a: Action }) => {
      for (const id of ids) {
        if (a === 'remove') await api.removeContainer(id)
        else await api.containerAction(id, a)
      }
    },
    onSuccess: refresh,
  })
  const removeImage = useMutation({ mutationFn: (id: string) => api.removeImage(id), onSuccess: refresh })

  const groups = useMemo(() => groupContainers(containers.data ?? []), [containers.data])
  const visible = groups.filter((g) => matches(g, q))
  const group = groups.find((g) => g.key === openGroup)
  const shownImages = (images.data ?? []).filter((i) => !q || `${i.repository}:${i.tag}`.toLowerCase().includes(q.toLowerCase()))
  const runningTotal = groups.reduce((n, g) => n + g.running, 0)
  const containerTotal = groups.reduce((n, g) => n + g.containers.length, 0)

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader title="Containers"
        subtitle={up ? `${groups.length} applications · ${runningTotal} of ${containerTotal} containers running` : 'Local Docker containers and images.'}
        actions={<Button icon={<RefreshCw className="size-4" />} onClick={refresh}>Refresh</Button>} />

      {status.data && !up && (
        <div className="mb-4 flex items-center gap-2 rounded-lg bg-warning-soft px-3 py-2 text-sm text-warning">
          <span className="size-2 rounded-full bg-warning" />{status.data.message}
        </div>
      )}
      <ErrorBox error={action.error ?? removeImage.error ?? containers.error} />

      {up && (
        <>
          <div className="mb-4 flex flex-wrap items-center gap-2">
            <div className="relative min-w-64 flex-1">
              <Search className="pointer-events-none absolute top-2.5 left-3 size-4 text-muted" />
              <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search applications, containers, images or ports" className="pl-9" />
            </div>
            <ViewToggle value={view} onChange={setView} />
          </div>

          {containers.isLoading && <Spinner />}
          {containers.data && visible.length === 0 && (
            <EmptyState icon={<Container className="size-5" />} title={q ? `Nothing matches "${q}"` : 'No containers'} />
          )}

          {view === 'boxes' ? (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {visible.map((g) => <GroupBox key={g.key} group={g} onOpen={() => setOpenGroup(g.key)} />)}
            </div>
          ) : (
            visible.length > 0 && <GroupList groups={visible} onOpen={(key, container) => { setOpenGroup(key); setOpenContainer(container) }} onAction={(ids, a) => action.mutate({ ids, a })} />
          )}

          <Card className="mt-8 overflow-hidden">
            <button onClick={() => setShowImages(!showImages)} className="flex w-full cursor-pointer items-center gap-2 px-4 py-3 text-left">
              {showImages ? <ChevronDown className="size-4" /> : <ChevronRight className="size-4" />}
              <span className="text-sm font-semibold">Images</span>
              <span className="text-xs text-muted">{images.data?.length ?? 0} total{q ? ` · ${shownImages.length} match` : ''}</span>
            </button>
            {showImages && (
              <table className="w-full border-t border-line text-sm">
                <thead className="bg-surface-2/60 text-left text-xs text-muted">
                  <tr><th className="px-4 py-2.5 font-medium">Repository</th><th className="px-4 py-2.5 font-medium">Tag</th><th className="px-4 py-2.5 font-medium">Size</th><th className="px-4 py-2.5 font-medium">Created</th><th /></tr>
                </thead>
                <tbody className="divide-y divide-line">
                  {shownImages.map((img) => (
                    <tr key={img.id + img.tag}>
                      <td className="px-4 py-2.5 font-medium">{img.repository}</td>
                      <td className="px-4 py-2.5"><Badge>{img.tag}</Badge></td>
                      <td className="px-4 py-2.5 text-muted">{img.size}</td>
                      <td className="px-4 py-2.5 text-muted">{img.createdSince}</td>
                      <td className="px-4 py-2.5 text-right">
                        <ConfirmButton icon={<Trash2 className="size-3.5" />} confirmLabel="Remove?"
                          onConfirm={() => removeImage.mutate(img.repository === '<none>' ? img.id : `${img.repository}:${img.tag}`)} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </Card>
        </>
      )}
      {group && <GroupModal key={group.key + (openContainer ?? '')} group={group} initial={openContainer} busy={action.isPending} onAction={(ids, a) => action.mutate({ ids, a })} onClose={() => { setOpenGroup(undefined); setOpenContainer(undefined) }} />}
    </div>
  )
}

// ---------------------------------------------------------------- boxes

function StatusBar({ group }: { group: Group }) {
  return (
    <div className="flex h-1.5 gap-0.5 overflow-hidden rounded-full">
      {group.containers.map((c) => (
        <div key={c.id} className={cx('flex-1', c.state === 'running' ? 'bg-success' : c.state === 'exited' ? 'bg-line' : 'bg-warning')} />
      ))}
    </div>
  )
}

function GroupBox({ group, onOpen }: { group: Group; onOpen: () => void }) {
  const ports = [...new Set(group.containers.flatMap((c) => hostPorts(c.ports)))]
  return (
    <button onClick={onOpen} className="group flex cursor-pointer flex-col rounded-xl border border-line bg-surface p-4 text-left transition hover:border-accent/50 hover:shadow-sm">
      <div className="flex items-start gap-3">
        <div className={cx('grid size-10 shrink-0 place-items-center rounded-lg', group.running > 0 ? 'bg-accent-soft text-accent' : 'bg-surface-2 text-muted')}>
          {group.compose ? <Layers className="size-5" /> : <Container className="size-5" />}
        </div>
        <div className="min-w-0 flex-1">
          <div className="truncate font-semibold">{group.title}</div>
          <div className="text-xs text-muted">
            {group.compose ? `Compose · ${group.containers.length} container${group.containers.length === 1 ? '' : 's'}` : group.containers[0].image}
          </div>
        </div>
        <Badge tone={group.running === group.containers.length ? 'success' : group.running > 0 ? 'warning' : 'neutral'}>
          {group.running}/{group.containers.length} up
        </Badge>
      </div>
      <div className="mt-3"><StatusBar group={group} /></div>
      {group.compose && (
        <div className="mt-3 flex flex-wrap gap-1">
          {group.containers.slice(0, 6).map((c) => (
            <span key={c.id} className="flex items-center gap-1 rounded-md bg-surface-2 px-1.5 py-0.5 text-[11px]">
              <span className={cx('size-1.5 rounded-full', c.state === 'running' ? 'bg-success' : 'bg-muted/50')} />
              {c.composeService ?? c.name}
            </span>
          ))}
          {group.containers.length > 6 && <span className="px-1 text-[11px] text-muted">+{group.containers.length - 6} more</span>}
        </div>
      )}
      <div className="mt-auto flex items-center gap-2 pt-3 text-xs text-muted">
        {ports.length > 0 ? ports.slice(0, 4).map((p) => <code key={p} className="font-mono">:{p}</code>) : <span>no published ports</span>}
        <span className="ml-auto text-accent opacity-0 transition group-hover:opacity-100">Details →</span>
      </div>
    </button>
  )
}

// ---------------------------------------------------------------- list

function GroupList({ groups, onOpen, onAction }: { groups: Group[]; onOpen: (key: string, container?: string) => void; onAction: (ids: string[], a: Action) => void }) {
  const [expanded, setExpanded] = useState<Set<string>>(new Set())
  const toggle = (key: string) => setExpanded((s) => {
    const n = new Set(s)
    if (n.has(key)) n.delete(key)
    else n.add(key)
    return n
  })
  return (
    <Card className="overflow-hidden">
      <table className="w-full text-sm">
        <thead className="bg-surface-2/60 text-left text-xs text-muted">
          <tr><th className="w-8" /><th className="px-3 py-2.5 font-medium">Application / container</th><th className="px-3 py-2.5 font-medium">Image</th><th className="px-3 py-2.5 font-medium">State</th><th className="px-3 py-2.5 font-medium">Ports</th><th /></tr>
        </thead>
        <tbody className="divide-y divide-line">
          {groups.map((g) => {
            const open = expanded.has(g.key)
            return [
              <tr key={g.key} className="cursor-pointer hover:bg-surface-2/50" onClick={() => toggle(g.key)}>
                <td className="pl-3 text-muted">{open ? <ChevronDown className="size-4" /> : <ChevronRight className="size-4" />}</td>
                <td className="px-3 py-2.5">
                  <span className="flex items-center gap-2 font-medium">
                    {g.compose ? <Layers className="size-4 text-accent" /> : <Container className="size-4 text-accent" />}{g.title}
                  </span>
                </td>
                <td className="px-3 py-2.5 text-muted">{g.compose ? `${g.containers.length} container${g.containers.length === 1 ? '' : 's'}` : g.containers[0].image}</td>
                <td className="px-3 py-2.5">
                  <Badge tone={g.running === g.containers.length ? 'success' : g.running > 0 ? 'warning' : 'neutral'}>{g.running}/{g.containers.length} up</Badge>
                </td>
                <td className="px-3 py-2.5 font-mono text-[11px] text-muted">{[...new Set(g.containers.flatMap((c) => hostPorts(c.ports)))].map((p) => `:${p}`).join(' ') || '–'}</td>
                <td className="px-3 py-2.5 text-right" onClick={(e) => e.stopPropagation()}>
                  <Button size="sm" variant="ghost" onClick={() => onOpen(g.key)}>Details</Button>
                </td>
              </tr>,
              ...(open ? g.containers.map((c) => (
                <tr key={c.id} className="bg-surface-2/30">
                  <td />
                  <td className="py-2 pr-3 pl-9">
                    <div className="font-medium">{c.composeService ?? c.name}</div>
                    <div className="font-mono text-[11px] text-muted">{c.name}</div>
                  </td>
                  <td className="px-3 py-2 text-muted">{c.image}</td>
                  <td className="px-3 py-2"><Badge tone={stateTone(c.state)}>{c.state}</Badge><div className="mt-0.5 text-[11px] text-muted">{c.status}</div></td>
                  <td className="px-3 py-2 font-mono text-[11px] text-muted">{hostPorts(c.ports).map((p) => `:${p}`).join(' ') || '–'}</td>
                  <td className="px-3 py-2"><ContainerActions container={c} onAction={onAction} onLogs={() => onOpen(g.key, c.id)} /></td>
                </tr>
              )) : []),
            ]
          })}
        </tbody>
      </table>
    </Card>
  )
}

function ContainerActions({ container: c, onAction, onLogs }: { container: ContainerInfo; onAction: (ids: string[], a: Action) => void; onLogs?: () => void }) {
  return (
    <div className="flex justify-end gap-1" onClick={(e) => e.stopPropagation()}>
      {onLogs && <Button size="sm" variant="ghost" icon={<ScrollText className="size-3.5" />} onClick={onLogs}>Logs</Button>}
      {c.state === 'running'
        ? <Button size="sm" variant="ghost" icon={<Square className="size-3.5" />} onClick={() => onAction([c.id], 'stop')} title="Stop" />
        : <Button size="sm" variant="ghost" icon={<Play className="size-3.5" />} onClick={() => onAction([c.id], 'start')} title="Start" />}
      <Button size="sm" variant="ghost" icon={<RotateCw className="size-3.5" />} onClick={() => onAction([c.id], 'restart')} title="Restart" />
      <ConfirmButton icon={<Trash2 className="size-3.5" />} confirmLabel="Remove?" onConfirm={() => onAction([c.id], 'remove')} />
    </div>
  )
}

// ---------------------------------------------------------------- details

function GroupModal({ group, initial, busy, onAction, onClose }: { group: Group; initial?: string; busy: boolean; onAction: (ids: string[], a: Action) => void; onClose: () => void }) {
  const [selected, setSelected] = useState(initial ?? group.containers[0]?.id)
  const [tab, setTab] = useState<'logs' | 'details'>('logs')
  const current = group.containers.find((c) => c.id === selected) ?? group.containers[0]
  const ids = group.containers.map((c) => c.id)
  return (
    <Modal open size="xl" onClose={onClose}
      title={<span className="flex items-center gap-2">{group.compose ? <Layers className="size-4 text-accent" /> : <Container className="size-4 text-accent" />}{group.title}
        <Badge tone={group.running === group.containers.length ? 'success' : group.running > 0 ? 'warning' : 'neutral'}>{group.running}/{group.containers.length} up</Badge></span>}
      footer={<>
        {group.containers.length > 1 && (
          <div className="mr-auto flex gap-2">
            <Button icon={<Play className="size-4" />} loading={busy} onClick={() => onAction(ids, 'start')}>Start all</Button>
            <Button icon={<Square className="size-4" />} loading={busy} onClick={() => onAction(ids, 'stop')}>Stop all</Button>
            <Button icon={<RotateCw className="size-4" />} loading={busy} onClick={() => onAction(ids, 'restart')}>Restart all</Button>
          </div>
        )}
        <Button variant="ghost" onClick={onClose}>Close</Button>
      </>}>
      {group.containers.length === 0 ? <p className="text-sm text-muted">This application has no containers any more.</p> : (
        <div className="grid gap-4 lg:grid-cols-[300px_minmax(0,1fr)]">
          <ul className="space-y-2">
            {group.containers.map((c) => (
              <li key={c.id}>
                <button onClick={() => setSelected(c.id)}
                  className={cx('w-full cursor-pointer rounded-lg border px-3 py-2.5 text-left transition', current?.id === c.id ? 'border-accent bg-accent-soft' : 'border-line hover:border-accent/40')}>
                  <div className="flex items-center gap-2">
                    <span className={cx('size-2 shrink-0 rounded-full', c.state === 'running' ? 'bg-success' : c.state === 'exited' ? 'bg-muted/50' : 'bg-warning')} />
                    <span className="truncate text-sm font-medium">{c.composeService ?? c.name}</span>
                  </div>
                  <div className="mt-0.5 truncate pl-4 text-[11px] text-muted">{c.status}</div>
                </button>
              </li>
            ))}
          </ul>
          {current && (
            <div className="min-w-0 space-y-3">
              <div className="flex items-center gap-2">
                <div className="min-w-0">
                  <div className="truncate font-semibold">{current.name}</div>
                  <div className="truncate text-xs text-muted">{current.image}</div>
                </div>
                <div className="ml-auto"><ContainerActions container={current} onAction={onAction} /></div>
              </div>
              <div className="flex gap-1 border-b border-line" role="tablist">
                {([['logs', 'Logs', <ScrollText key="i" className="size-3.5" />], ['details', 'Details', <Info key="i" className="size-3.5" />]] as const).map(([id, label, icon]) => (
                  <button key={id} role="tab" aria-selected={tab === id} onClick={() => setTab(id)}
                    className={cx('-mb-px flex cursor-pointer items-center gap-1.5 border-b-2 px-3 py-1.5 text-sm transition',
                      tab === id ? 'border-accent font-medium text-accent' : 'border-transparent text-muted hover:text-fg')}>
                    {icon}{label}
                  </button>
                ))}
              </div>
              {tab === 'logs'
                ? <ContainerLogs key={current.id} name={current.name} />
                : <ContainerDetailsPanel id={current.id} ports={hostPorts(current.ports)} />}
            </div>
          )}
        </div>
      )}
    </Modal>
  )
}

function ContainerDetailsPanel({ id, ports }: { id: string; ports: number[] }) {
  const details = useQuery({ queryKey: ['container', id], queryFn: () => api.containerDetails(id), refetchInterval: 5000 })
  if (details.isLoading) return <Spinner />
  if (!details.data) return <ErrorBox error={details.error} />
  const d = details.data
  const fmt = (t: string) => (!t || t.startsWith('0001') ? '–' : new Date(t).toLocaleString())
  return (
    <div className="space-y-3">
      <div className="grid gap-2 sm:grid-cols-3">
        <Fact label="State" value={<span className="flex items-center gap-1.5"><Badge tone={stateTone(d.state)}>{d.state}</Badge>{d.health && <Badge tone={d.health === 'healthy' ? 'success' : 'warning'}>{d.health}</Badge>}</span>} />
        <Fact label="Started" value={fmt(d.startedAt)} />
        <Fact label={d.state === 'running' ? 'Restart policy' : 'Exit code'} value={d.state === 'running' ? `${d.restartPolicy || 'no'}${d.restartCount ? ` · ${d.restartCount} restarts` : ''}` : String(d.exitCode ?? '–')} />
      </div>
      {ports.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {ports.map((p) => (
            <a key={p} href={`http://localhost:${p}`} target="_blank" rel="noreferrer"
              className="flex items-center gap-1 rounded-lg border border-line px-2.5 py-1 text-xs hover:border-accent hover:text-accent">
              localhost:{p}<ExternalLink className="size-3" />
            </a>
          ))}
        </div>
      )}
      <Section title="Ports">{d.ports.length ? d.ports.map((p) => <Chip key={p}>{p}</Chip>) : <Empty />}</Section>
      <Section title="Networks">{d.networks.length ? d.networks.map((n) => <Chip key={n}>{n}</Chip>) : <Empty />}</Section>
      <Section title="Volumes / mounts">{d.mounts.length ? d.mounts.map((m) => <Chip key={m}>{m}</Chip>) : <Empty />}</Section>
      <Section title={`Environment (${d.envNames.length} variables - values hidden)`}>
        {d.envNames.length ? d.envNames.map((e) => <Chip key={e}>{e}</Chip>) : <Empty />}
      </Section>
      <Section title="Command"><code className="block w-full rounded-lg bg-surface-2 px-2.5 py-1.5 font-mono text-[11px] break-all">{d.command || '–'}</code></Section>
      <details className="rounded-lg border border-line">
        <summary className="cursor-pointer px-3 py-2 text-xs font-semibold">Labels ({Object.keys(d.labels).length})</summary>
        <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)] gap-x-3 gap-y-1 border-t border-line px-3 py-2 font-mono text-[11px]">
          {Object.entries(d.labels).map(([k, v]) => <div key={k} className="contents"><dt className="truncate text-muted" title={k}>{k}</dt><dd className="break-all">{v}</dd></div>)}
        </dl>
      </details>
      <div className="text-[11px] text-muted">Created {fmt(d.createdAt)} · id {d.id}</div>
    </div>
  )
}

function Fact({ label, value }: { label: string; value: ReactNode }) {
  return (
    <div className="rounded-lg border border-line px-3 py-2">
      <div className="text-[11px] text-muted">{label}</div>
      <div className="mt-0.5 text-sm">{value}</div>
    </div>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <div className="mb-1 text-xs font-semibold">{title}</div>
      <div className="flex flex-wrap gap-1.5">{children}</div>
    </div>
  )
}

function Chip({ children }: { children: ReactNode }) {
  return <span className="rounded-md bg-surface-2 px-2 py-0.5 font-mono text-[11px] break-all">{children}</span>
}

function Empty() {
  return <span className="text-xs text-muted">none</span>
}

/** Live container logs in the same viewer as pipeline runs (copy, wrap, full screen). */
function ContainerLogs({ name }: { name: string }) {
  const [events, setEvents] = useState<LogLine[]>([])
  const [ended, setEnded] = useState(false)
  useEffect(() => {
    setEvents([])
    setEnded(false)
    const source = new EventSource(api.containerLogsUrl(name))
    source.addEventListener('log', (m) => {
      const d = JSON.parse((m as MessageEvent).data) as { timestamp: string | null; line: string }
      setEvents((l) => [...l.slice(-5000), { type: 'LOG', timestamp: d.timestamp ?? '', stream: null, line: d.line }])
    })
    source.onerror = () => { source.close(); setEnded(true) }
    return () => source.close()
  }, [name])
  return (
    <div>
      <LogConsole events={events} height="min(60vh, 560px)" title={`Logs · ${name}`} />
      {ended && <div className="mt-1 text-[11px] text-muted">The log stream ended (the container stopped). Reopen the tab to load it again.</div>}
    </div>
  )
}
