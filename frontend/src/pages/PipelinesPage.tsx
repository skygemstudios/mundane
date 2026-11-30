import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChevronRight, Clock, ListOrdered, Plus, Workflow } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api/client'
import { timeAgo } from '../components/Blade'
import { engineIcon } from '../components/engineIcons'
import { RunStatusBadge } from '../components/StatusBadge'
import { ViewToggle, useViewMode } from '../components/ViewToggle'
import { Badge, Button, Card, EmptyState, ErrorBox, Field, Input, Modal, PageHeader, Spinner, cx } from '../components/ui'

export function PipelinesPage() {
  const pipelines = useQuery({ queryKey: ['pipelines'], queryFn: api.pipelines })
  const templates = useQuery({ queryKey: ['templates', {}], queryFn: () => api.templates() })
  const [creating, setCreating] = useState(false)
  const [view, setView] = useViewMode('pipelines', 'boxes')
  const navigate = useNavigate()
  const engineOf = (template: string) => templates.data?.find((t) => t.name === template)?.engine ?? 'command@1'
  const open = (id: string) => navigate(`/pipelines/${id}`)

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader title="Pipelines" subtitle="Reusable chains of templates. Projects pick them, provide the values and run them."
        actions={<>
          <ViewToggle value={view} onChange={setView} />
          <Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setCreating(true)}>New pipeline</Button>
        </>} />
      <ErrorBox error={pipelines.error} />
      {pipelines.isLoading && <Spinner />}
      {pipelines.data?.length === 0 && (
        <EmptyState icon={<Workflow className="size-5" />} title="No pipelines yet"
          action={<Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setCreating(true)}>Create a pipeline</Button>}>
          Pipelines chain templates into steps, e.g. build → image → run.
        </EmptyState>
      )}

      {pipelines.data && pipelines.data.length > 0 && view === 'boxes' && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {pipelines.data.map((p) => (
            <div key={p.id} role="button" tabIndex={0} onClick={() => open(p.id)} onKeyDown={(e) => { if (e.key === 'Enter') open(p.id) }}
              className="group flex cursor-pointer flex-col rounded-xl border border-line bg-surface p-4 text-left transition hover:border-accent/50 hover:shadow-sm">
              <div className="flex items-start gap-3">
                <div className="grid size-10 shrink-0 place-items-center rounded-lg bg-accent-soft text-accent"><Workflow className="size-5" /></div>
                <div className="min-w-0 flex-1">
                  <div className="truncate font-semibold" title={p.name}>{p.name}</div>
                  <div className="truncate text-xs text-muted">{p.description ?? `${p.stepTemplates.length} steps`}</div>
                </div>
                {p.lastRunStatus
                  ? <Link to={`/runs/${p.lastRunId}`} onClick={(e) => e.stopPropagation()}><RunStatusBadge status={p.lastRunStatus} /></Link>
                  : <Badge>not run</Badge>}
              </div>
              <div className="mt-3 flex h-1.5 gap-0.5 overflow-hidden rounded-full">
                {p.stepTemplates.length === 0 && <div className="flex-1 bg-line" />}
                {p.stepTemplates.map((_, i) => <div key={i} className={cx('flex-1', STATUS_BAR[p.lastRunStatus ?? ''] ?? 'bg-line')} />)}
              </div>
              <StepFlow steps={p.stepTemplates} engineOf={engineOf} />
              <div className="mt-auto flex items-center gap-3 pt-3 text-xs text-muted">
                <span className="flex items-center gap-1" title="Steps"><ListOrdered className="size-3.5" />{p.stepTemplates.length}</span>
                {p.lastRunAt && <span className="flex items-center gap-1" title={new Date(p.lastRunAt).toLocaleString()}><Clock className="size-3.5" />{timeAgo(p.lastRunAt)}</span>}
                <span className="ml-auto text-accent opacity-0 transition group-hover:opacity-100">Edit →</span>
              </div>
            </div>
          ))}
        </div>
      )}

      {pipelines.data && pipelines.data.length > 0 && view === 'list' && (
        <Card className="overflow-hidden">
          <table className="w-full text-sm">
            <thead className="bg-surface-2/60 text-left text-xs text-muted">
              <tr><th className="px-4 py-2.5 font-medium">Pipeline</th><th className="px-3 py-2.5 font-medium">Steps</th><th className="px-3 py-2.5 font-medium">Last run</th><th /></tr>
            </thead>
            <tbody className="divide-y divide-line">
              {pipelines.data.map((p) => (
                <tr key={p.id} onClick={() => open(p.id)} className="cursor-pointer hover:bg-surface-2/50">
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-2.5"><Workflow className="size-4 shrink-0 text-accent" /><span className="font-medium">{p.name}</span></div>
                    {p.description && <div className="mt-0.5 truncate pl-6.5 text-xs text-muted">{p.description}</div>}
                  </td>
                  <td className="px-3 py-3"><StepFlow steps={p.stepTemplates} engineOf={engineOf} compact /></td>
                  <td className="px-3 py-3 text-xs text-muted">
                    {p.lastRunStatus ? <span className="flex items-center gap-1.5"><RunStatusBadge status={p.lastRunStatus} />{timeAgo(p.lastRunAt)}</span> : '–'}
                  </td>
                  <td className="px-3 py-3 text-right"><ChevronRight className="size-4 text-muted" /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      {creating && <NewPipelineModal onClose={() => setCreating(false)} />}
    </div>
  )
}

const STATUS_BAR: Record<string, string> = { SUCCEEDED: 'bg-success', FAILED: 'bg-danger', RUNNING: 'bg-info animate-pulse', CANCELLED: 'bg-muted/60' }

/** Steps as a small flow: engine icon + template name, chained with arrows. */
function StepFlow({ steps, engineOf, compact }: { steps: string[]; engineOf: (t: string) => string; compact?: boolean }) {
  if (steps.length === 0) return <div className={cx('text-xs text-muted', !compact && 'mt-3')}>No steps yet</div>
  return (
    <div className={cx('flex flex-wrap items-center gap-1', !compact && 'mt-3')}>
      {steps.map((t, i) => (
        <span key={i} className="flex items-center gap-1">
          {i > 0 && <ChevronRight className="size-3 text-muted opacity-60" />}
          <span className="flex items-center gap-1 rounded-md bg-surface-2 px-1.5 py-0.5 text-[11px]" title={`${t} (${engineOf(t)})`}>
            <span className="text-accent">{engineIcon(engineOf(t), 'size-3')}</span>
            <span className="font-mono">{t}</span>
          </span>
        </span>
      ))}
    </div>
  )
}

function NewPipelineModal({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const client = useQueryClient()
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const create = useMutation({
    mutationFn: () => api.createPipeline({
      name, description,
      steps: [],
    }),
    onSuccess: (p) => {
      client.invalidateQueries({ queryKey: ['pipelines'] })
      navigate(`/pipelines/${p.id}`)
    },
  })
  const fieldError = (f: string) => (create.error as { errors?: { field: string; message: string }[] })?.errors?.find((e) => e.field === f)?.message
  return (
    <Modal open onClose={onClose} title="New pipeline"
      footer={<>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
        <Button variant="primary" loading={create.isPending} onClick={() => create.mutate()}>Create</Button>
      </>}>
      <div className="space-y-4">
        <Field label="Name" required hint="Any name you like - you can rename it later" error={fieldError('name')}>
          <Input autoFocus value={name} onChange={(e) => setName(e.target.value)} placeholder="Orders API → Docker" />
        </Field>
        <Field label="Description">
          <Input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="What does it deploy?" />
        </Field>
        <p className="text-xs text-muted">Add steps in the builder. Values such as the project folder come from the projects that use the pipeline.</p>
        {create.error && !fieldError('name') ? <ErrorBox error={create.error} /> : null}
      </div>
    </Modal>
  )
}
