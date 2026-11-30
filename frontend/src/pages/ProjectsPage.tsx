import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Braces, ChevronRight, Clock, FolderGit2, Pencil, Play, Plus, Sparkles, Workflow, X } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { ProjectDetail, ProjectPipeline } from '../api/types'
import { Blade, timeAgo } from '../components/Blade'
import { InfoTip } from '../components/InfoTip'
import { PipelinePicker } from '../components/PipelinePicker'
import { ProjectRunModal } from '../components/ProjectRunModal'
import { RunStatusBadge } from '../components/StatusBadge'
import { VariableFields, humanize } from '../components/VariableFields'
import { ViewToggle, useViewMode } from '../components/ViewToggle'
import { useDetected } from '../components/useDetected'
import { useProjectVariables } from '../components/useProjectVariables'
import { Badge, Button, Card, EmptyState, ErrorBox, Field, Input, Modal, PageHeader, Spinner, cx } from '../components/ui'

export function ProjectsPage() {
  const projects = useQuery({ queryKey: ['projects'], queryFn: api.projects })
  const [running, setRunning] = useState<{ project: ProjectDetail; pipeline: ProjectPipeline }>()
  const [creating, setCreating] = useState(false)
  const [view, setView] = useViewMode('projects', 'boxes')
  const [params, setParams] = useSearchParams()
  const client = useQueryClient()

  const selectedId = params.get('project')
  const selected = projects.data?.find((p) => p.id === selectedId)
  // keep the last project in the blade while it slides out
  const [shown, setShown] = useState<ProjectDetail>()
  useEffect(() => { if (selected) setShown(selected) }, [selected])
  const select = (id: string | null) => setParams(id ? { project: id } : {}, { replace: true })
  const close = useCallback(() => setParams({}, { replace: true }), [setParams])
  const run = (project: ProjectDetail, pipeline: ProjectPipeline) => setRunning({ project, pipeline })

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader title="Projects" subtitle="Each project runs its pipelines with its own values."
        actions={<>
          <ViewToggle value={view} onChange={setView} />
          <Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setCreating(true)}>New project</Button>
        </>} />
      <ErrorBox error={projects.error} />
      {projects.isLoading && <Spinner />}
      {projects.data?.length === 0 && (
        <EmptyState icon={<FolderGit2 className="size-5" />} title="No projects yet"
          action={<Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setCreating(true)}>Create a project</Button>}>
          A project is one of your applications: pick the pipelines that build, run or deploy it and fill in the values their templates need.
        </EmptyState>
      )}

      {projects.data && projects.data.length > 0 && (view === 'boxes' ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {projects.data.map((p) => <ProjectBox key={p.id} project={p} selected={p.id === selectedId} onSelect={() => select(p.id)} />)}
        </div>
      ) : (
        <ProjectList projects={projects.data} selectedId={selectedId} onSelect={select} onRun={run} />
      ))}

      <Blade open={!!selected} onClose={close}>
        {shown && <ProjectBlade project={selected ?? shown} onClose={close} onRun={(pl) => run(selected ?? shown, pl)} />}
      </Blade>

      {running && (
        <ProjectRunModal projectId={running.project.id} projectName={running.project.name}
          pipelineId={running.pipeline.id} pipelineName={running.pipeline.name ?? running.pipeline.id}
          onClose={() => { setRunning(undefined); client.invalidateQueries({ queryKey: ['projects'] }) }} />
      )}
      {creating && <NewProjectModal onClose={() => setCreating(false)} />}
    </div>
  )
}

const RUN_COLOR: Record<string, string> = {
  SUCCEEDED: 'bg-success', FAILED: 'bg-danger', RUNNING: 'bg-info animate-pulse', CANCELLED: 'bg-muted/60', SKIPPED: 'bg-muted/60',
}
const dotColor = (pl: ProjectPipeline) => (!pl.name ? 'bg-danger' : !pl.ready ? 'bg-warning' : RUN_COLOR[pl.lastRunStatus ?? ''] ?? 'bg-line')

function projectHealth(p: ProjectDetail) {
  const missing = p.variables.filter((v) => v.missing).length
  if (p.pipelines.some((x) => !x.name)) return { tone: 'danger' as const, label: 'pipeline missing' }
  if (missing > 0) return { tone: 'warning' as const, label: `${missing} value${missing === 1 ? '' : 's'} needed` }
  return { tone: 'success' as const, label: 'ready' }
}

/** Card in the style of the Containers page: icon, status bar (one segment per pipeline), pipeline chips. */
function ProjectBox({ project: p, selected, onSelect }: { project: ProjectDetail; selected: boolean; onSelect: () => void }) {
  const health = projectHealth(p)
  const folder = p.variables.find((v) => v.name === 'projectDir')?.value
  return (
    <div role="button" tabIndex={0} onClick={onSelect} onKeyDown={(e) => { if (e.key === 'Enter') onSelect() }}
      className={cx('group flex cursor-pointer flex-col rounded-xl border bg-surface p-4 text-left transition hover:shadow-sm',
        selected ? 'border-accent ring-1 ring-accent/30' : 'border-line hover:border-accent/50')}>
      <div className="flex items-start gap-3">
        <div className={cx('grid size-10 shrink-0 place-items-center rounded-lg', health.tone === 'success' ? 'bg-accent-soft text-accent' : 'bg-warning-soft text-warning')}>
          <FolderGit2 className="size-5" />
        </div>
        <div className="min-w-0 flex-1">
          <Link to={`/projects/${p.id}`} onClick={(e) => e.stopPropagation()} className="block truncate font-semibold hover:text-accent hover:underline">{p.name}</Link>
          <div className="truncate text-xs text-muted">{p.description ?? (folder ? folder.split('/').pop() : `${p.pipelines.length} pipelines`)}</div>
        </div>
        <Badge tone={health.tone}>{health.label}</Badge>
      </div>
      <div className="mt-3 flex h-1.5 gap-0.5 overflow-hidden rounded-full">
        {p.pipelines.map((pl) => <div key={pl.id} className={cx('flex-1', dotColor(pl))} />)}
      </div>
      <div className="mt-3 flex flex-wrap gap-1">
        {p.pipelines.map((pl) => (
          <span key={pl.id} className="flex max-w-full items-center gap-1 rounded-md bg-surface-2 px-1.5 py-0.5 text-[11px]">
            <span className={cx('size-1.5 shrink-0 rounded-full', dotColor(pl))} />
            <span className="truncate">{pl.name ?? pl.id}</span>
          </span>
        ))}
      </div>
      <div className="mt-auto flex items-center gap-3 pt-3 text-xs text-muted">
        <span className="flex items-center gap-1" title="Variables"><Braces className="size-3.5" />{p.variables.length}</span>
        <span className="flex items-center gap-1" title="Pipelines"><Workflow className="size-3.5" />{p.pipelines.length}</span>
        {p.lastRunAt && <span className="flex items-center gap-1" title={new Date(p.lastRunAt).toLocaleString()}><Clock className="size-3.5" />{timeAgo(p.lastRunAt)}</span>}
        <span className="ml-auto text-accent opacity-0 transition group-hover:opacity-100">Variables →</span>
      </div>
    </div>
  )
}

/** Table-like list in the style of the Containers list view. */
function ProjectList({ projects, selectedId, onSelect, onRun }: {
  projects: ProjectDetail[]; selectedId: string | null; onSelect: (id: string) => void; onRun: (p: ProjectDetail, pl: ProjectPipeline) => void
}) {
  return (
    <Card className="overflow-hidden">
      <table className="w-full text-sm">
        <thead className="bg-surface-2/60 text-left text-xs text-muted">
          <tr><th className="px-4 py-2.5 font-medium">Project</th><th className="px-3 py-2.5 font-medium">Pipelines</th><th className="px-3 py-2.5 font-medium">Status</th><th className="px-3 py-2.5 font-medium">Last run</th><th /></tr>
        </thead>
        <tbody className="divide-y divide-line">
          {projects.map((p) => {
            const health = projectHealth(p)
            return (
              <tr key={p.id} onClick={() => onSelect(p.id)} className={cx('cursor-pointer align-top transition', p.id === selectedId ? 'bg-accent-soft/50' : 'hover:bg-surface-2/50')}>
                <td className="px-4 py-3">
                  <div className="flex items-center gap-2.5">
                    <FolderGit2 className="size-4 shrink-0 text-accent" />
                    <Link to={`/projects/${p.id}`} onClick={(e) => e.stopPropagation()} className="font-medium hover:text-accent hover:underline">{p.name}</Link>
                  </div>
                  {p.description && <div className="mt-0.5 truncate pl-6.5 text-xs text-muted">{p.description}</div>}
                </td>
                <td className="px-3 py-3">
                  <ul className="space-y-1.5">
                    {p.pipelines.map((pl) => (
                      <li key={pl.id} className="flex items-center gap-2">
                        <span className={cx('size-2 shrink-0 rounded-full', dotColor(pl))} />
                        <span className="truncate">{pl.name ?? `${pl.id} (deleted)`}</span>
                        <Button size="sm" variant="ghost" className="ml-auto" icon={<Play className="size-3.5" />} disabled={!pl.ready}
                          title={pl.ready ? 'Run' : pl.stepCount === 0 ? 'No steps yet' : `Needs ${pl.missingVariables.join(', ')}`}
                          onClick={(e) => { e.stopPropagation(); onRun(p, pl) }} />
                      </li>
                    ))}
                  </ul>
                </td>
                <td className="px-3 py-3"><Badge tone={health.tone}>{health.label}</Badge></td>
                <td className="px-3 py-3 text-xs text-muted">{p.lastRunStatus ? <span className="flex items-center gap-1.5"><RunStatusBadge status={p.lastRunStatus} />{timeAgo(p.lastRunAt)}</span> : '–'}</td>
                <td className="px-3 py-3 text-right"><ChevronRight className="size-4 text-muted" /></td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </Card>
  )
}

/** Slide-in panel: variables as key / value (details behind the info icon) and the pipelines to run. */
function ProjectBlade({ project: p, onClose, onRun }: { project: ProjectDetail; onClose: () => void; onRun: (pl: ProjectPipeline) => void }) {
  const health = projectHealth(p)
  return (
    <>
      <div className="flex items-start gap-3 border-b border-line px-5 py-4">
        <div className="grid size-10 shrink-0 place-items-center rounded-lg bg-accent-soft text-accent"><FolderGit2 className="size-5" /></div>
        <div className="min-w-0 flex-1">
          <Link to={`/projects/${p.id}`} className="block truncate text-base font-semibold hover:text-accent hover:underline">{p.name}</Link>
          <div className="mt-0.5"><Badge tone={health.tone}>{health.label}</Badge></div>
        </div>
        <Button size="sm" variant="ghost" icon={<X className="size-4" />} title="Close (Esc)" onClick={onClose} />
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto">
        <div className="px-5 pt-4 pb-2 text-xs font-semibold tracking-wide text-muted uppercase">Variables</div>
        {p.variables.length === 0 ? <p className="px-5 text-sm text-muted">No variables.</p> : (
          <dl className="mx-5 divide-y divide-line rounded-lg border border-line">
            {p.variables.map((v) => (
              <div key={v.name} className="flex items-start gap-3 px-3 py-2.5">
                <dt className="flex w-32 shrink-0 items-center gap-1.5 pt-0.5">
                  <span className={cx('size-1.5 shrink-0 rounded-full', v.missing ? 'bg-warning' : 'bg-success')} />
                  <code className="truncate font-mono text-xs" title={v.name}>{v.name}</code>
                </dt>
                <dd className="min-w-0 flex-1 font-mono text-xs break-all">
                  {v.value ?? (v.detectedFrom
                    ? <span className="flex items-center gap-1.5">{v.defaultValue}<span className="flex items-center gap-0.5 rounded bg-accent-soft px-1 font-sans text-[10px] text-accent" title={v.detectedFrom}><Sparkles className="size-3" />auto</span></span>
                    : v.defaultValue ? <span className="text-muted">{v.defaultValue} (default)</span> : <span className="font-sans text-warning">not set</span>)}
                </dd>
                <InfoTip>
                  <div className="mb-1 font-semibold">{humanize(v.name)}</div>
                  <div className="text-muted">Used by</div>
                  <ul className="mt-0.5 list-disc space-y-0.5 pl-4">{v.usedBy.map((u) => <li key={u}>{u}</li>)}</ul>
                </InfoTip>
              </div>
            ))}
          </dl>
        )}

        <div className="px-5 pt-5 pb-2 text-xs font-semibold tracking-wide text-muted uppercase">Pipelines</div>
        <ul className="mx-5 mb-5 divide-y divide-line rounded-lg border border-line">
          {p.pipelines.map((pl) => (
            <li key={pl.id} className="flex items-center gap-2.5 px-3 py-2.5">
              <span className={cx('size-2 shrink-0 rounded-full', dotColor(pl))} />
              <span className="min-w-0 flex-1 truncate text-sm">{pl.name ?? `${pl.id} (deleted)`}</span>
              {pl.lastRunAt && <span className="text-[11px] text-muted">{timeAgo(pl.lastRunAt)}</span>}
              <Button size="sm" variant="primary" icon={<Play className="size-3.5" />} disabled={!pl.ready}
                title={pl.ready ? undefined : pl.stepCount === 0 ? 'No steps yet' : `Needs ${pl.missingVariables.join(', ')}`}
                onClick={() => onRun(pl)}>Run</Button>
            </li>
          ))}
        </ul>
      </div>

      <div className="border-t border-line px-5 py-3">
        <Link to={`/projects/${p.id}`}><Button className="w-full" icon={<Pencil className="size-4" />}>Open project</Button></Link>
      </div>
    </>
  )
}

function NewProjectModal({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const client = useQueryClient()
  const pipelines = useQuery({ queryKey: ['pipelines'], queryFn: api.pipelines })
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [pipelineIds, setPipelineIds] = useState<string[]>([])
  const [values, setValues] = useState<Record<string, string>>({})
  const { variables: required, loading } = useProjectVariables(pipelineIds, pipelines.data)
  const variables = useDetected(required, values)

  const create = useMutation({
    mutationFn: () => api.createProject({ name, description, pipelineIds, variables: values }),
    onSuccess: (p) => { client.invalidateQueries({ queryKey: ['projects'] }); navigate(`/projects/${p.id}`) },
  })
  const fieldError = (f: string) => (create.error as { errors?: { field: string; message: string }[] })?.errors?.find((e) => e.field === f)?.message

  return (
    <Modal open size="lg" onClose={onClose} title="New project"
      footer={<>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
        <Button variant="primary" loading={create.isPending} disabled={pipelineIds.length === 0} onClick={() => create.mutate()}>Create project</Button>
      </>}>
      <div className="space-y-4">
        <Field label="Name" required error={fieldError('name')}>
          <Input autoFocus value={name} onChange={(e) => setName(e.target.value)} placeholder="Orders service" />
        </Field>
        <Field label="Description">
          <Input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Optional" />
        </Field>
        <Field label="Pipelines" required group hint="E.g. one to run it locally and one to deploy it to Docker" error={fieldError('pipelineIds')}>
          <PipelinePicker value={pipelineIds} onChange={setPipelineIds} pipelines={pipelines.data ?? []} />
        </Field>
        {pipelineIds.length > 0 && (
          <div className="border-t border-line pt-4">
            <div className="mb-3 text-xs font-semibold">Values for the pipelines' templates</div>
            {loading ? <Spinner /> : <VariableFields variables={variables} values={values} onChange={setValues} />}
          </div>
        )}
        {create.error && !fieldError('name') && !fieldError('pipelineIds') ? <ErrorBox error={create.error} /> : null}
      </div>
    </Modal>
  )
}
