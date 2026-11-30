import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChevronLeft, RotateCcw, Square, Trash2 } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import { RunView, TERMINAL_RUN, formatDuration } from '../components/RunView'
import { Badge, Button, Card, ConfirmButton, ErrorBox, PageHeader, Spinner } from '../components/ui'

export function RunDetailPage() {
  const { runId = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const run = useQuery({ queryKey: ['run', runId], queryFn: () => api.run(runId) })
  const rerun = useMutation({
    mutationFn: (fromStep?: number) => api.rerun(runId, fromStep),
    onSuccess: (r) => { client.invalidateQueries({ queryKey: ['runs'] }); navigate(`/runs/${r.id}`) },
  })
  const remove = useMutation({ mutationFn: () => api.deleteRun(runId), onSuccess: () => { client.invalidateQueries({ queryKey: ['runs'] }); navigate('/runs') } })

  if (run.isLoading) return <div className="p-8"><Spinner /></div>
  if (!run.data) return <div className="p-8"><ErrorBox error={run.error} /></div>
  const r = run.data
  const finished = TERMINAL_RUN.includes(r.status)
  const firstFailed = r.steps.find((s) => s.status === 'FAILED' || s.status === 'CANCELLED')

  return (
    <div className="mx-auto max-w-[1500px] px-8 py-8">
      <Link to="/runs" className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-fg"><ChevronLeft className="size-4" />Runs</Link>
      <PageHeader
        title={<span className="flex items-center gap-2"><Link to={`/pipelines/${r.pipelineId}`} className="hover:text-accent">{r.pipelineName}</Link><Badge>{r.id.slice(0, 8)}</Badge></span>}
        subtitle={<>Started {new Date(r.startedAt).toLocaleString()}{r.durationMillis != null && finished ? ` · took ${formatDuration(r.durationMillis)}` : ''}
          {r.projectId && <> · project <Link to={`/projects/${r.projectId}`} className="text-accent">{r.projectName}</Link></>}
          {r.rerunOf && <> · re-run of <Link to={`/runs/${r.rerunOf}`} className="text-accent">{r.rerunOf.slice(0, 8)}</Link></>}</>}
        actions={<>
          {!finished && <Button variant="danger" icon={<Square className="size-3.5" />} onClick={() => api.cancelRun(runId)}>Cancel</Button>}
          {finished && firstFailed && (
            <Button icon={<RotateCcw className="size-4" />} loading={rerun.isPending} onClick={() => rerun.mutate(firstFailed.index)}>
              Re-run from "{firstFailed.name}"
            </Button>
          )}
          {finished && <Button variant="primary" icon={<RotateCcw className="size-4" />} loading={rerun.isPending} onClick={() => rerun.mutate(0)}>Re-run all</Button>}
          {finished && <ConfirmButton size="md" icon={<Trash2 className="size-4" />} confirmLabel="Delete run?" onConfirm={() => remove.mutate()}>Delete</ConfirmButton>}
        </>}
      />
      <ErrorBox error={rerun.error ?? remove.error} />
      <div className="grid gap-4 xl:grid-cols-[1fr_260px]">
        <Card className="p-4"><RunView key={runId} runId={runId} logHeight="70vh" /></Card>
        <Card>
          <div className="border-b border-line px-4 py-3 text-sm font-semibold">Variables</div>
          <dl className="space-y-2 px-4 py-3 text-xs">
            {Object.entries(r.variables).map(([k, v]) => (
              <div key={k}><dt className="text-muted">{k}</dt><dd className="font-mono break-all">{String(v)}</dd></div>
            ))}
          </dl>
        </Card>
      </div>
    </div>
  )
}
