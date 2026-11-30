import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { PlayCircle, Trash2, X } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { formatDuration } from '../components/RunView'
import { RunStatusBadge } from '../components/StatusBadge'
import { Button, Card, ConfirmButton, EmptyState, ErrorBox, PageHeader, Select, Spinner } from '../components/ui'

export function RunsPage() {
  const client = useQueryClient()
  const [pipeline, setPipeline] = useState('')
  const [project, setProject] = useState('')
  const [status, setStatus] = useState('')
  const [selected, setSelected] = useState<Set<string>>(new Set())
  const [notice, setNotice] = useState<string>()
  const pipelines = useQuery({ queryKey: ['pipelines'], queryFn: api.pipelines })
  const projects = useQuery({ queryKey: ['projects'], queryFn: api.projects })
  const runs = useQuery({
    queryKey: ['runs', pipeline, project, status],
    queryFn: () => api.runs({ pipeline: pipeline || undefined, project: project || undefined, status: status || undefined, limit: 500 }),
    refetchInterval: (q) => (q.state.data?.some((r) => r.status === 'RUNNING') ? 2000 : false),
  })

  const deletable = useMemo(() => (runs.data ?? []).filter((r) => r.status !== 'RUNNING').map((r) => r.id), [runs.data])
  const visibleSelected = deletable.filter((id) => selected.has(id))
  const allSelected = deletable.length > 0 && visibleSelected.length === deletable.length
  const toggle = (id: string) => setSelected((s) => {
    const next = new Set(s)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    return next
  })

  const remove = useMutation({
    mutationFn: () => api.deleteRuns(visibleSelected),
    onSuccess: (r) => {
      setSelected(new Set())
      setNotice(`Deleted ${r.deleted.length} run${r.deleted.length === 1 ? '' : 's'}`
        + (r.skipped.length ? ` · skipped ${r.skipped.length} (${[...new Set(r.skipped.map((s) => s.reason))].join(', ')})` : ''))
      client.invalidateQueries({ queryKey: ['runs'] })
      client.invalidateQueries({ queryKey: ['projects'] })
      client.invalidateQueries({ queryKey: ['pipelines'] })
    },
  })

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader title="Runs" subtitle="History of every pipeline run." />
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <Select value={project} onChange={(e) => setProject(e.target.value)} className="w-56">
          <option value="">All projects</option>
          {projects.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </Select>
        <Select value={pipeline} onChange={(e) => setPipeline(e.target.value)} className="w-56">
          <option value="">All pipelines</option>
          {pipelines.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </Select>
        <Select value={status} onChange={(e) => setStatus(e.target.value)} className="w-40">
          <option value="">Any status</option>
          {['RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED'].map((s) => <option key={s} value={s}>{s.toLowerCase()}</option>)}
        </Select>
        {visibleSelected.length > 0 && (
          <div className="ml-auto flex items-center gap-2">
            <span className="text-sm text-muted">{visibleSelected.length} selected</span>
            <Button size="md" variant="ghost" icon={<X className="size-4" />} onClick={() => setSelected(new Set())}>Clear</Button>
            <ConfirmButton size="md" icon={<Trash2 className="size-4" />} loading={remove.isPending}
              confirmLabel={`Delete ${visibleSelected.length} run${visibleSelected.length === 1 ? '' : 's'}?`} onConfirm={() => remove.mutate()}>
              Delete selected
            </ConfirmButton>
          </div>
        )}
      </div>
      {notice && (
        <div className="mb-3 flex items-center gap-2 rounded-lg bg-success-soft px-3 py-2 text-sm text-success">
          {notice}<button className="ml-auto cursor-pointer" onClick={() => setNotice(undefined)}><X className="size-4" /></button>
        </div>
      )}
      <ErrorBox error={runs.error ?? remove.error} />
      {runs.isLoading && <Spinner />}
      {runs.data?.length === 0 && <EmptyState icon={<PlayCircle className="size-5" />} title="No runs">Run a pipeline from a project.</EmptyState>}
      {runs.data && runs.data.length > 0 && (
        <Card className="overflow-hidden">
          <table className="w-full text-sm">
            <thead className="bg-surface-2/60 text-left text-xs text-muted">
              <tr>
                <th className="w-10 px-4 py-2.5">
                  <input type="checkbox" aria-label="Select all runs" className="size-4 cursor-pointer accent-[var(--accent)]"
                    checked={allSelected} disabled={deletable.length === 0}
                    onChange={() => setSelected(allSelected ? new Set() : new Set(deletable))} />
                </th>
                <th className="px-4 py-2.5 font-medium">Project</th>
                <th className="px-4 py-2.5 font-medium">Pipeline</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium">Started</th>
                <th className="px-4 py-2.5 font-medium">Duration</th>
                <th className="px-4 py-2.5 font-medium">Failed step</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {runs.data.map((r) => {
                const running = r.status === 'RUNNING'
                return (
                  <tr key={r.id} className={selected.has(r.id) ? 'bg-accent-soft/50' : 'hover:bg-surface-2/50'}>
                    <td className="px-4 py-3">
                      <input type="checkbox" aria-label="Select run" className="size-4 cursor-pointer accent-[var(--accent)] disabled:cursor-not-allowed"
                        checked={selected.has(r.id)} disabled={running} title={running ? 'A running run cannot be deleted' : undefined}
                        onChange={() => toggle(r.id)} />
                    </td>
                    <td className="px-4 py-3">{r.projectId ? <Link to={`/runs/${r.id}`} className="font-medium hover:text-accent">{r.projectName}</Link> : <span className="text-muted">–</span>}</td>
                    <td className="px-4 py-3"><Link to={`/runs/${r.id}`} className={r.projectId ? 'text-muted hover:text-accent' : 'font-medium hover:text-accent'}>{r.pipelineName}</Link></td>
                    <td className="px-4 py-3"><RunStatusBadge status={r.status} /></td>
                    <td className="px-4 py-3 text-muted">{new Date(r.startedAt).toLocaleString()}</td>
                    <td className="px-4 py-3 text-muted">{r.durationMillis != null ? formatDuration(r.durationMillis) : '–'}</td>
                    <td className="px-4 py-3 text-muted">{r.failedStep ?? '–'}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Card>
      )}
    </div>
  )
}
