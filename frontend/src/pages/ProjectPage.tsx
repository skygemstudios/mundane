import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, ChevronLeft, FlaskConical, Play, Save, Trash2 } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import { PipelinePicker } from '../components/PipelinePicker'
import { DryRunReport } from '../components/DryRunReport'
import { ProjectRunModal } from '../components/ProjectRunModal'
import { formatDuration } from '../components/RunView'
import { RunStatusBadge } from '../components/StatusBadge'
import { VariableFields } from '../components/VariableFields'
import { ViewToggle, useViewMode } from '../components/ViewToggle'
import { useDetected } from '../components/useDetected'
import { useProjectVariables } from '../components/useProjectVariables'
import { Badge, Button, Card, CardHeader, ConfirmButton, ErrorBox, Modal, Spinner } from '../components/ui'

export function ProjectPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const project = useQuery({ queryKey: ['project', id], queryFn: () => api.project(id) })
  const pipelines = useQuery({ queryKey: ['pipelines'], queryFn: api.pipelines })
  const runs = useQuery({ queryKey: ['runs', 'project', id], queryFn: () => api.runs({ project: id, limit: 15 }) })

  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [pipelineIds, setPipelineIds] = useState<string[]>([])
  const [values, setValues] = useState<Record<string, string>>({})
  const [running, setRunning] = useState<string>()
  const [dryRun, setDryRun] = useState<string>()
  const [variablesView, setVariablesView] = useViewMode('project-variables', 'boxes')

  const saved = useMemo(() => project.data && ({
    name: project.data.name,
    description: project.data.description ?? '',
    pipelineIds: project.data.pipelines.map((p) => p.id),
    values: Object.fromEntries(project.data.variables.filter((v) => v.value).map((v) => [v.name, v.value!])),
  }), [project.data])

  useEffect(() => {
    if (!saved) return
    setName(saved.name)
    setDescription(saved.description)
    setPipelineIds(saved.pipelineIds)
    setValues(saved.values)
  }, [saved])

  // the variables follow the selected pipelines' templates
  const { variables: required, loading } = useProjectVariables(pipelineIds, pipelines.data)
  const shownValues = useMemo(() => {
    const names = new Set(required.map((v) => v.name))
    return Object.fromEntries(Object.entries(values).filter(([k, v]) => names.has(k) && v))
  }, [values, required])
  const variables = useDetected(required, shownValues)

  const dirty = !!saved && (name !== saved.name || description !== saved.description
    || JSON.stringify(pipelineIds) !== JSON.stringify(saved.pipelineIds)
    || (!loading && JSON.stringify(shownValues) !== JSON.stringify(Object.fromEntries(Object.entries(saved.values).filter(([k]) => variables.some((v) => v.name === k))))))

  const save = useMutation({
    mutationFn: () => api.updateProject(id, { name, description, pipelineIds, variables: shownValues }),
    onSuccess: (d) => { client.setQueryData(['project', id], d); client.invalidateQueries({ queryKey: ['projects'] }) },
  })
  const remove = useMutation({ mutationFn: () => api.deleteProject(id), onSuccess: () => { client.invalidateQueries({ queryKey: ['projects'] }); navigate('/') } })

  if (project.isLoading) return <div className="p-8"><Spinner /></div>
  if (!project.data) return <div className="p-8"><ErrorBox error={project.error} /></div>

  const status = (pipelineId: string) => project.data!.pipelines.find((p) => p.id === pipelineId)
  const runPipeline = async (pipelineId: string) => {
    if (dirty) await save.mutateAsync()
    setRunning(pipelineId)
  }

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <Link to="/" className="mb-4 inline-flex items-center gap-1 text-sm text-muted hover:text-fg"><ChevronLeft className="size-4" />Projects</Link>
      <div className="mb-6 flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2">
            <input value={name} onChange={(e) => setName(e.target.value)} title="Rename the project"
              className="-mx-1 w-full max-w-lg rounded-md bg-transparent px-1 text-xl font-semibold tracking-tight outline-none hover:bg-surface-2 focus:bg-surface-2" />
            {dirty && <Badge tone="warning">unsaved</Badge>}
          </div>
          <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Add a description"
            className="-mx-1 mt-1 w-full max-w-lg rounded-md bg-transparent px-1 text-sm text-muted outline-none placeholder:text-muted/60 hover:bg-surface-2 focus:bg-surface-2" />
        </div>
        <div className="flex items-center gap-2">
          <ConfirmButton size="md" icon={<Trash2 className="size-4" />} confirmLabel="Delete project?" onConfirm={() => remove.mutate()}>Delete</ConfirmButton>
          <Button variant="primary" icon={<Save className="size-4" />} loading={save.isPending} disabled={!dirty || pipelineIds.length === 0} onClick={() => save.mutate()}>Save</Button>
        </div>
      </div>
      <ErrorBox error={save.error ?? remove.error} />

      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="space-y-4">
          <Card>
            <CardHeader title="Variables" subtitle="The values this project's pipelines need - they follow the pipelines you add or remove."
              actions={<ViewToggle value={variablesView} onChange={setVariablesView} size="sm" />} />
            <div className="p-4">
              {pipelineIds.length === 0 ? <p className="text-sm text-muted">Add a pipeline first.</p>
                : loading ? <Spinner /> : <VariableFields variables={variables} values={shownValues} onChange={setValues} view={variablesView} projectId={id} />}
            </div>
          </Card>
          <Card>
            <CardHeader title="Pipelines" subtitle="Run any of them with this project's values" />
            <div className="p-4">
              <PipelinePicker value={pipelineIds} onChange={setPipelineIds} pipelines={pipelines.data ?? []}
                renderActions={(pid) => {
                  const s = status(pid)
                  const unsavedPipeline = !saved?.pipelineIds.includes(pid)
                  const missing = variables.filter((v) => v.usedBy.some((u) => u.startsWith(`${pipelines.data?.find((p) => p.id === pid)?.name} ›`)) && !shownValues[v.name] && !v.defaultValue)
                  return (
                    <div className="flex items-center gap-2">
                      {s?.lastRunStatus && <Link to={`/runs/${s.lastRunId}`}><RunStatusBadge status={s.lastRunStatus} /></Link>}
                      {missing.length > 0 && <Badge tone="warning"><AlertTriangle className="size-3" />needs {missing.map((m) => m.name).join(', ')}</Badge>}
                      <Button size="sm" icon={<FlaskConical className="size-3.5" />} disabled={unsavedPipeline}
                        title="Render every step with this project's values and run the checks - nothing is executed"
                        onClick={async () => { if (dirty) await save.mutateAsync(); setDryRun(pid) }}>Dry run</Button>
                      <Button size="sm" variant="primary" icon={<Play className="size-3.5" />}
                        disabled={missing.length > 0 || (s ? s.stepCount === 0 : false) || unsavedPipeline && !dirty}
                        title={unsavedPipeline ? 'Saved before running' : undefined}
                        onClick={() => runPipeline(pid)}>Run</Button>
                    </div>
                  )
                }} />
            </div>
          </Card>
        </div>

        <Card className="h-fit">
          <CardHeader title="Recent runs" />
          <ul className="divide-y divide-line">
            {runs.data?.length === 0 && <li className="px-4 py-3 text-sm text-muted">Not run yet.</li>}
            {runs.data?.map((r) => (
              <li key={r.id}>
                <Link to={`/runs/${r.id}`} className="block px-4 py-2.5 hover:bg-surface-2">
                  <div className="flex items-center gap-2">
                    <RunStatusBadge status={r.status} />
                    <span className="truncate text-sm">{r.pipelineName}</span>
                  </div>
                  <div className="mt-0.5 flex text-[11px] text-muted">
                    <span>{new Date(r.startedAt).toLocaleString()}</span>
                    <span className="ml-auto">{r.durationMillis != null ? formatDuration(r.durationMillis) : ''}</span>
                  </div>
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      </div>
      {dryRun && (
        <ProjectDryRunModal projectId={id} pipelineId={dryRun} pipelineName={pipelines.data?.find((p) => p.id === dryRun)?.name ?? dryRun}
          onClose={() => setDryRun(undefined)} />
      )}
      {running && (
        <ProjectRunModal projectId={id} projectName={name} pipelineId={running}
          pipelineName={pipelines.data?.find((p) => p.id === running)?.name ?? running}
          onClose={() => { setRunning(undefined); runs.refetch(); project.refetch() }} />
      )}
    </div>
  )
}

function ProjectDryRunModal({ projectId, pipelineId, pipelineName, onClose }: { projectId: string; pipelineId: string; pipelineName: string; onClose: () => void }) {
  const result = useQuery({ queryKey: ['dry-run', projectId, pipelineId], queryFn: () => api.dryRunProject(projectId, pipelineId), gcTime: 0 })
  return (
    <Modal open size="xl" onClose={onClose}
      title={<span className="flex items-center gap-2"><FlaskConical className="size-4 text-accent" />Dry run <span className="font-normal text-muted">· {pipelineName}</span></span>}
      footer={<><Button variant="ghost" onClick={onClose}>Close</Button><Button variant="primary" loading={result.isFetching} onClick={() => result.refetch()}>Check again</Button></>}>
      <ErrorBox error={result.error} />
      {result.isLoading && <Spinner label="Rendering steps…" />}
      {result.data && <DryRunReport result={result.data} />}
    </Modal>
  )
}
