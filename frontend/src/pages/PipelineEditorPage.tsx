import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, ChevronLeft, Copy, GripVertical, Info, Plus, Save, Search, ShieldCheck, Trash2, X } from 'lucide-react'
import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import type { PipelineStep, TemplateDefinition, TemplateSummary, ValidationReport } from '../api/types'
import { Badge, Button, Card, CardHeader, ConfirmButton, ErrorBox, Field, Input, Modal, Select, Spinner, cx } from '../components/ui'
import { ValidationList } from '../components/ValidationList'
import { engineIcon } from '../components/engineIcons'

interface Draft {
  name: string
  description: string | null
  steps: PipelineStep[]
}

export function PipelineEditorPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const pipeline = useQuery({ queryKey: ['pipeline', id], queryFn: () => api.pipeline(id) })
  const templates = useQuery({ queryKey: ['templates', {}], queryFn: () => api.templates() })

  const [draft, setDraft] = useState<Draft>()
  useEffect(() => {
    if (pipeline.data) setDraft({ name: pipeline.data.name, description: pipeline.data.description, steps: pipeline.data.steps })
  }, [pipeline.data])
  const dirty = useMemo(() => !!draft && !!pipeline.data && JSON.stringify(draft) !==
    JSON.stringify({ name: pipeline.data.name, description: pipeline.data.description, steps: pipeline.data.steps }), [draft, pipeline.data])

  const [selected, setSelected] = useState<number>()
  const [report, setReport] = useState<ValidationReport>()
  const [duplicating, setDuplicating] = useState(false)
  // variables the saved pipeline's templates use - suggested when a step input references a project value
  const required = useQuery({ queryKey: ['pipeline-variables', id], queryFn: () => api.pipelineVariables(id) })

  const save = useMutation({
    mutationFn: () => api.updatePipeline(id, draft!),
    onSuccess: (p) => {
      client.setQueryData(['pipeline', id], p)
      client.invalidateQueries({ queryKey: ['pipelines'] })
      client.invalidateQueries({ queryKey: ['pipeline-variables', id] })
      client.invalidateQueries({ queryKey: ['projects'] })
    },
  })
  const saveIfDirty = async () => { if (dirty) await save.mutateAsync() }
  const validate = useMutation({ mutationFn: async () => { await saveIfDirty(); return api.validatePipeline(id) }, onSuccess: setReport })
  const remove = useMutation({ mutationFn: () => api.deletePipeline(id), onSuccess: () => { client.invalidateQueries({ queryKey: ['pipelines'] }); navigate('/pipelines') } })

  if (!draft) return <div className="p-8">{pipeline.error ? <ErrorBox error={pipeline.error} /> : <Spinner />}</div>

  const setSteps = (steps: PipelineStep[]) => setDraft({ ...draft, steps })
  const addStep = (t: TemplateSummary, at = draft.steps.length) => {
    const step: PipelineStep = {
      name: t.description ? t.name.replace(/-/g, ' ').replace(/^\w/, (c) => c.toUpperCase()) : t.name,
      template: t.name, version: t.latestVersion ? String(t.latestVersion) : 'draft',
      inputs: {}, vars: {}, continueOnError: false, timeoutSeconds: null,
    }
    const steps = [...draft.steps]
    steps.splice(at, 0, step)
    setSteps(steps)
    setSelected(at)
  }
  const move = (from: number, to: number) => {
    if (to < 0 || to >= draft.steps.length || from === to) return
    const steps = [...draft.steps]
    const [s] = steps.splice(from, 1)
    steps.splice(to, 0, s)
    setSteps(steps)
    setSelected(to)
  }

  return (
    <div className="flex h-full flex-col">
      <div className="flex flex-wrap items-center gap-3 border-b border-line bg-surface px-6 py-3">
        <Link to="/pipelines" className="text-muted hover:text-fg"><ChevronLeft className="size-5" /></Link>
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <input value={draft.name} onChange={(e) => setDraft({ ...draft, name: e.target.value })} title="Rename the pipeline"
              className="w-80 max-w-full rounded-md bg-transparent px-1 -mx-1 font-semibold outline-none hover:bg-surface-2 focus:bg-surface-2" />
            {dirty && <Badge tone="warning">unsaved</Badge>}
            <span className="font-mono text-[11px] text-muted" title="Id used in links and run history">{id}</span>
          </div>
          <input value={draft.description ?? ''} onChange={(e) => setDraft({ ...draft, description: e.target.value })}
            placeholder="Add a description" className="w-96 max-w-full bg-transparent text-xs text-muted outline-none placeholder:text-muted/60" />
        </div>
        <div className="ml-auto flex flex-wrap items-center gap-2">
          <ConfirmButton size="md" icon={<Trash2 className="size-4" />} loading={remove.isPending} confirmLabel="Delete pipeline?" onConfirm={() => remove.mutate()}>Delete</ConfirmButton>
          <Button variant="ghost" icon={<Copy className="size-4" />} onClick={() => setDuplicating(true)}>Duplicate</Button>
          <Button icon={<ShieldCheck className="size-4" />} loading={validate.isPending} onClick={() => validate.mutate()}>Validate</Button>
          <Button variant="primary" icon={<Save className="size-4" />} loading={save.isPending} disabled={!dirty} onClick={() => save.mutate()}>Save</Button>
        </div>
      </div>
      {(save.error || remove.error || validate.error) && <div className="px-6 pt-3"><ErrorBox error={save.error ?? remove.error ?? validate.error} /></div>}

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-4 overflow-y-auto p-4 xl:grid-cols-[260px_minmax(0,1fr)_400px] xl:overflow-hidden">
        <Palette templates={templates.data ?? []} onAdd={(t) => addStep(t)} />

        <div className="space-y-4 xl:overflow-y-auto">
          <Card className="flex items-start gap-3 px-4 py-3 text-sm">
            <Info className="mt-0.5 size-4 shrink-0 text-accent" />
            <div className="min-w-0">
              <div>Values come from the projects that use this pipeline - run it from a project.</div>
              {required.data && required.data.length > 0 && (
                <div className="mt-1 flex flex-wrap items-center gap-1 text-xs text-muted">
                  Projects provide:
                  {required.data.map((v) => <code key={v.name} className="rounded bg-surface-2 px-1.5 py-0.5 font-mono">{v.name}</code>)}
                </div>
              )}
            </div>
          </Card>
          <Card>
            <CardHeader title="Steps" subtitle="Run top to bottom - drag to reorder, drop templates from the palette" />
            <StepList steps={draft.steps} selected={selected} onSelect={setSelected} onMove={move}
              onRemove={(i) => { setSteps(draft.steps.filter((_, j) => j !== i)); setSelected(undefined) }}
              onDropTemplate={(templateName, at) => {
                const t = templates.data?.find((x) => x.name === templateName)
                if (t) addStep(t, at)
              }} />
          </Card>
          {report && (
            <Card>
              <CardHeader title="Validation" actions={<Button size="sm" variant="ghost" icon={<X className="size-3.5" />} onClick={() => setReport(undefined)} />} />
              <div className="p-4"><ValidationList report={report} /></div>
            </Card>
          )}
        </div>

        <Card className="xl:overflow-y-auto">
          {selected !== undefined && draft.steps[selected] ? (
            <StepEditor key={selected + draft.steps[selected].template} step={draft.steps[selected]} variables={(required.data ?? []).map((v) => v.name)}
              onChange={(step) => setSteps(draft.steps.map((s, i) => (i === selected ? step : s)))} />
          ) : (
            <div className="p-6 text-sm text-muted">Select a step to edit its version, inputs and options.</div>
          )}
        </Card>
      </div>

      {duplicating && <DuplicateModal id={id} name={draft.name} onClose={() => setDuplicating(false)} />}
    </div>
  )
}

// ---------------------------------------------------------------------------

function Palette({ templates, onAdd }: { templates: TemplateSummary[]; onAdd: (t: TemplateSummary) => void }) {
  const [q, setQ] = useState('')
  const groups = useMemo(() => {
    const filtered = templates.filter((t) => !q || t.name.includes(q.toLowerCase()) || t.description?.toLowerCase().includes(q.toLowerCase()))
    const map = new Map<string, TemplateSummary[]>()
    filtered.forEach((t) => map.set(t.category ?? 'Other', [...(map.get(t.category ?? 'Other') ?? []), t]))
    return [...map.entries()].sort(([a], [b]) => a.localeCompare(b))
  }, [templates, q])
  return (
    <Card className="flex flex-col xl:overflow-hidden">
      <CardHeader title="Templates" subtitle="Click + or drag into the steps" />
      <div className="p-3">
        <div className="relative">
          <Search className="pointer-events-none absolute top-2.5 left-3 size-4 text-muted" />
          <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search" className="pl-9" />
        </div>
      </div>
      <div className="min-h-0 flex-1 space-y-4 overflow-y-auto px-3 pb-3">
        {groups.map(([category, items]) => (
          <div key={category}>
            <div className="mb-1.5 text-[11px] font-semibold tracking-wide text-muted uppercase">{category}</div>
            <ul className="space-y-1">
              {items.map((t) => (
                <li key={t.name} draggable onDragStart={(e) => e.dataTransfer.setData('application/x-mundane-template', t.name)}
                  className="group flex cursor-grab items-start gap-2 rounded-lg border border-line bg-surface px-2.5 py-2 hover:border-accent/40">
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-1.5">
                      <span className="shrink-0 text-accent">{engineIcon(t.engine, 'size-3.5')}</span>
                      <span className="truncate text-sm font-medium">{t.name}</span>
                      {!t.latestVersion && <span className="text-[10px] text-warning">draft</span>}
                    </div>
                    {t.description && <div className="mt-0.5 line-clamp-2 text-[11px] leading-snug text-muted" title={t.description}>{t.description}</div>}
                  </div>
                  <button onClick={() => onAdd(t)} className="rounded-md p-1 text-muted hover:bg-accent-soft hover:text-accent cursor-pointer" title="Add as last step">
                    <Plus className="size-4" />
                  </button>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
    </Card>
  )
}

function StepList({ steps, selected, onSelect, onMove, onRemove, onDropTemplate }: {
  steps: PipelineStep[]; selected?: number; onSelect: (i: number) => void; onMove: (from: number, to: number) => void
  onRemove: (i: number) => void; onDropTemplate: (template: string, at: number) => void
}) {
  const [dragOver, setDragOver] = useState<number>()
  const drop = (e: React.DragEvent, at: number) => {
    e.preventDefault()
    setDragOver(undefined)
    const template = e.dataTransfer.getData('application/x-mundane-template')
    const from = e.dataTransfer.getData('application/x-mundane-step')
    if (template) onDropTemplate(template, at)
    else if (from !== '') onMove(Number(from), at > Number(from) ? at - 1 : at)
  }
  return (
    <ol className="space-y-2 p-3" onDragOver={(e) => e.preventDefault()} onDrop={(e) => drop(e, steps.length)}>
      {steps.length === 0 && (
        <li className="rounded-lg border border-dashed border-line px-4 py-8 text-center text-sm text-muted">
          Drop a template here, or click <Plus className="inline size-3.5" /> in the palette.
        </li>
      )}
      {steps.map((s, i) => (
        <li key={i} draggable
          onDragStart={(e) => e.dataTransfer.setData('application/x-mundane-step', String(i))}
          onDragOver={(e) => { e.preventDefault(); e.stopPropagation(); setDragOver(i) }}
          onDragLeave={() => setDragOver(undefined)}
          onDrop={(e) => { e.stopPropagation(); drop(e, i) }}
          onClick={() => onSelect(i)}
          className={cx('flex cursor-pointer items-center gap-3 rounded-lg border px-3 py-2.5 transition',
            selected === i ? 'border-accent bg-accent-soft' : 'border-line bg-surface hover:border-accent/40',
            dragOver === i && 'border-t-4 border-t-accent')}>
          <GripVertical className="size-4 shrink-0 cursor-grab text-muted" />
          <div className="grid size-6 shrink-0 place-items-center rounded-full bg-surface-2 text-xs font-semibold">{i + 1}</div>
          <div className="min-w-0 flex-1">
            <div className="truncate text-sm font-medium">{s.name}</div>
            <div className="truncate text-xs text-muted">{s.template}@{s.version}</div>
          </div>
          {s.continueOnError && <Badge tone="warning">continue on error</Badge>}
          {Object.keys(s.vars ?? {}).length > 0 && <Badge tone="info">vars</Badge>}
          <div className="flex gap-0.5" onClick={(e) => e.stopPropagation()}>
            <Button size="sm" variant="ghost" icon={<ArrowUp className="size-3.5" />} disabled={i === 0} onClick={() => onMove(i, i - 1)} />
            <Button size="sm" variant="ghost" icon={<ArrowDown className="size-3.5" />} disabled={i === steps.length - 1} onClick={() => onMove(i, i + 1)} />
            <Button size="sm" variant="ghost" icon={<Trash2 className="size-3.5" />} onClick={() => onRemove(i)} />
          </div>
        </li>
      ))}
    </ol>
  )
}

function StepEditor({ step, variables, onChange }: { step: PipelineStep; variables: string[]; onChange: (s: PipelineStep) => void }) {
  const detail = useQuery({ queryKey: ['template', step.template], queryFn: () => api.template(step.template) })
  const definition = useQuery({
    queryKey: ['template-def', step.template, step.version === 'draft' ? 'draft' : Number(step.version)],
    queryFn: () => (step.version === 'draft' ? api.draft(step.template) : api.version(step.template, Number(step.version))),
  })
  const versions = [
    ...(detail.data?.versions.map((v) => ({ value: String(v.version), label: `v${v.version} · ${v.status.toLowerCase()}${v.verified ? ' ✓' : ''}` })) ?? []),
    ...(detail.data?.summary.hasDraft ? [{ value: 'draft', label: 'draft' }] : []),
  ]
  const setInput = (k: string, v: string) => {
    const inputs = { ...step.inputs }
    if (v === '') delete inputs[k]
    else inputs[k] = v
    onChange({ ...step, inputs })
  }
  const varList = Object.entries(step.vars ?? {})
  return (
    <div>
      <CardHeader title="Step" subtitle={<Link to={`/templates/${step.template}`} className="hover:text-accent">{step.template} ↗</Link>} />
      <div className="space-y-4 p-4">
        <Field label="Name"><Input value={step.name} onChange={(e) => onChange({ ...step, name: e.target.value })} /></Field>
        <Field label="Version" hint="Pinned - the step keeps using it until you change it">
          <Select value={step.version} onChange={(e) => onChange({ ...step, version: e.target.value })}>
            {versions.map((v) => <option key={v.value} value={v.value}>{v.label}</option>)}
          </Select>
        </Field>
        <Section title="Inputs" hint={<>A value like <code className="font-mono">{'{{vars.port}}'}</code> takes it from the project</>}>
          {definition.isLoading && <Spinner />}
          {definition.data?.inputs.length === 0 && <p className="text-xs text-muted">This template has no inputs.</p>}
          {definition.data && <InputFields definition={definition.data} values={step.inputs} onChange={setInput} variables={variables} />}
        </Section>
        <Section title="Variable overrides" hint="Only for this step, e.g. projectDir = {{vars.projectDir}}/backend">
          <div className="space-y-2">
            {varList.map(([k, v], i) => (
              <div key={i} className="flex gap-2">
                <Input value={k} className="font-mono text-[13px]" onChange={(e) => onChange({ ...step, vars: Object.fromEntries(varList.map((x, j) => (j === i ? [e.target.value, x[1]] : x))) })} />
                <Input value={v} className="font-mono text-[13px]" onChange={(e) => onChange({ ...step, vars: Object.fromEntries(varList.map((x, j) => (j === i ? [x[0], e.target.value] : x))) })} />
                <Button variant="ghost" icon={<Trash2 className="size-4" />} onClick={() => onChange({ ...step, vars: Object.fromEntries(varList.filter((_, j) => j !== i)) })} />
              </div>
            ))}
            <Button size="sm" variant="ghost" icon={<Plus className="size-3.5" />}
              onClick={() => onChange({ ...step, vars: { ...step.vars, projectDir: '{{vars.projectDir}}' } })}>Add override</Button>
          </div>
        </Section>
        <Section title="Options">
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={step.continueOnError} onChange={(e) => onChange({ ...step, continueOnError: e.target.checked })} className="size-4 accent-[var(--accent)]" />
            Continue the pipeline when this step fails
          </label>
          <Field label="Timeout override (seconds)" hint="Empty = the template's timeout">
            <Input type="number" min={1} value={step.timeoutSeconds ?? ''} onChange={(e) => onChange({ ...step, timeoutSeconds: e.target.value ? Number(e.target.value) : null })} />
          </Field>
        </Section>
      </div>
    </div>
  )
}

function InputFields({ definition, values, onChange, variables }: {
  definition: TemplateDefinition; values: Record<string, unknown>; onChange: (k: string, v: string) => void; variables: string[]
}) {
  return (
    <div className="space-y-3">
      <datalist id="pipeline-vars">{variables.map((v) => <option key={v} value={`{{vars.${v}}}`} />)}</datalist>
      {definition.inputs.map((input) => (
        <Field key={input.name} label={<span><code className="font-mono">{input.name}</code> <span className="text-muted">· {input.type.toLowerCase()}</span></span>}
          required={input.required} hint={input.description ?? undefined}>
          {input.type === 'BOOLEAN' || input.type === 'ENUM' ? (
            <Select value={values[input.name] === undefined ? '' : String(values[input.name])} onChange={(e) => onChange(input.name, e.target.value)}>
              <option value="">default ({String(input.defaultValue ?? '—')})</option>
              {(input.type === 'BOOLEAN' ? ['true', 'false'] : input.options ?? []).map((o) => <option key={o} value={o}>{o}</option>)}
              {variables.map((v) => <option key={v} value={`{{vars.${v}}}`}>{`{{vars.${v}}}`}</option>)}
            </Select>
          ) : (
            <Input list="pipeline-vars" value={values[input.name] === undefined ? '' : String(values[input.name])}
              placeholder={input.defaultValue == null ? '' : `default: ${input.defaultValue}`} onChange={(e) => onChange(input.name, e.target.value)} />
          )}
        </Field>
      ))}
    </div>
  )
}

function Section({ title, hint, children }: { title: string; hint?: ReactNode; children: ReactNode }) {
  return (
    <div className="space-y-2 border-t border-line pt-4">
      <div>
        <div className="text-xs font-semibold">{title}</div>
        {hint && <div className="text-xs text-muted">{hint}</div>}
      </div>
      {children}
    </div>
  )
}

function DuplicateModal({ id, name, onClose }: { id: string; name: string; onClose: () => void }) {
  const navigate = useNavigate()
  const client = useQueryClient()
  const [newName, setNewName] = useState(`${name} (copy)`)
  const dup = useMutation({
    mutationFn: () => api.duplicatePipeline(id, newName),
    onSuccess: (p) => { client.invalidateQueries({ queryKey: ['pipelines'] }); onClose(); navigate(`/pipelines/${p.id}`) },
  })
  return (
    <Modal open onClose={onClose} title={`Duplicate ${name}`}
      footer={<><Button variant="ghost" onClick={onClose}>Cancel</Button><Button variant="primary" loading={dup.isPending} onClick={() => dup.mutate()}>Duplicate</Button></>}>
      <Field label="New name" required><Input value={newName} onChange={(e) => setNewName(e.target.value)} /></Field>
      <div className="mt-3"><ErrorBox error={dup.error} /></div>
    </Modal>
  )
}
