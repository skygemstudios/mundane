import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, BadgeCheck, BookOpen, ChevronLeft, Download, Eye, FlaskConical, GitCompare, Pencil, Play, Rocket, Save, ShieldCheck, Trash2 } from 'lucide-react'
import { useEffect, useMemo, useState, type ReactNode } from 'react'
import Markdown from 'react-markdown'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api } from '../api/client'
import type { DraftPayload, PreviewResponse, TemplateDefinition, ValidationReport } from '../api/types'
import { CodeEditor } from '../components/CodeEditor'
import { DiffModal } from '../components/DiffModal'
import { InputsEditor } from '../components/InputsEditor'
import { SampleValues, type SampleProps } from '../components/SampleValues'
import { SchemaForm } from '../components/SchemaForm'
import { TemplateStatusBadge } from '../components/StatusBadge'
import { TestsPanel } from '../components/TestsPanel'
import { StepRunViewer } from '../components/StepRunViewer'
import { Badge, Button, Card, CardHeader, ConfirmButton, ErrorBox, Field, Input, Select, Spinner, Tabs, cx } from '../components/ui'
import { ValidationList } from '../components/ValidationList'
import { sampleInputs } from '../lib/schema'

type Mode = 'draft' | number
type RightTab = 'guide' | 'preview' | 'validate' | 'run' | 'tests'

const toPayload = (d: TemplateDefinition): DraftPayload => ({
  engine: d.engine, description: d.description, category: d.category, inputs: d.inputs, body: d.body,
})

export function TemplateEditorPage() {
  const { name = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()

  const detail = useQuery({ queryKey: ['template', name], queryFn: () => api.template(name) })
  const [mode, setMode] = useState<Mode | null>(null)

  // pick the initial view: the draft if there is one, otherwise the latest version
  useEffect(() => {
    if (detail.data && mode === null) {
      setMode(detail.data.summary.hasDraft ? 'draft' : (detail.data.versions[0]?.version ?? 'draft'))
    }
  }, [detail.data, mode])

  const definition = useQuery({
    queryKey: ['template-def', name, mode],
    queryFn: () => (mode === 'draft' ? api.draft(name) : api.version(name, mode as number)),
    enabled: mode !== null,
  })

  const [form, setForm] = useState<DraftPayload | null>(null)
  useEffect(() => {
    if (definition.data) setForm(toPayload(definition.data))
  }, [definition.data])

  const engine = useQuery({ queryKey: ['engine', form?.engine], queryFn: () => api.engine(form!.engine), enabled: !!form?.engine })

  const isDraft = mode === 'draft'
  const dirty = useMemo(() => !!form && !!definition.data && JSON.stringify(form) !== JSON.stringify(toPayload(definition.data)), [form, definition.data])

  // live validation while typing (debounced) - goes through the engine endpoint
  const [liveReport, setLiveReport] = useState<ValidationReport>()
  useEffect(() => {
    if (!form || !isDraft) return
    const t = setTimeout(() => {
      api.validateWithEngine(form.engine, form.inputs, form.body).then(setLiveReport).catch(() => setLiveReport(undefined))
    }, 500)
    return () => clearTimeout(t)
  }, [form, isDraft])

  const refresh = () => {
    client.invalidateQueries({ queryKey: ['template', name] })
    client.invalidateQueries({ queryKey: ['template-def', name] })
    client.invalidateQueries({ queryKey: ['templates'] })
  }

  const save = useMutation({
    mutationFn: () => api.saveDraft(name, form!),
    onSuccess: (d) => { client.setQueryData(['template-def', name, 'draft'], d); refresh() },
  })
  const saveIfDirty = async () => { if (isDraft && dirty) await save.mutateAsync() }

  const publish = useMutation({
    mutationFn: async () => { await saveIfDirty(); return api.publishDraft(name) },
    onSuccess: (d) => { setMode(d.version); refresh() },
  })
  const discard = useMutation({
    mutationFn: () => api.discardDraft(name),
    onSuccess: () => { const latest = detail.data?.versions[0]?.version; refresh(); if (latest) setMode(latest); else navigate('/templates') },
  })
  const editVersion = useMutation({
    mutationFn: () => api.draftFromVersion(name, mode as number),
    onSuccess: () => { setMode('draft'); refresh() },
  })
  const deprecate = useMutation({ mutationFn: () => api.deprecateVersion(name, mode as number), onSuccess: refresh })
  const remove = useMutation({ mutationFn: () => api.deleteTemplate(name), onSuccess: () => { refresh(); navigate('/templates') } })

  // shared sample values for Preview and Run
  const [projectDir, setProjectDir] = useState('')
  // only values the user edited are stored; everything else falls back to the input's default
  const [editedSample, setSample] = useState<Record<string, unknown>>({})
  const sample = useMemo(() => {
    const names = new Set(form?.inputs.map((i) => i.name))
    const edited = Object.fromEntries(Object.entries(editedSample).filter(([k]) => names.has(k)))
    return { ...sampleInputs(form?.inputs ?? []), ...edited }
  }, [form?.inputs, editedSample])

  const [tab, setTab] = useState<RightTab>('guide')
  const [comparing, setComparing] = useState(false)
  const actionError = save.error ?? publish.error ?? discard.error ?? editVersion.error ?? deprecate.error ?? remove.error

  if (detail.isLoading || !form) {
    return <div className="px-8 py-8">{detail.error ? <ErrorBox error={detail.error} /> : <Spinner />}</div>
  }

  const errorCount = liveReport?.issues.filter((i) => i.severity === 'ERROR').length ?? 0
  const readOnly = !isDraft

  return (
    <div className="flex h-full flex-col">
      {/* ---------- top bar ---------- */}
      <div className="flex flex-wrap items-center gap-3 border-b border-line bg-surface px-6 py-3">
        <Link to="/templates" className="text-muted hover:text-fg"><ChevronLeft className="size-5" /></Link>
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <h1 className="truncate font-semibold">{name}</h1>
            {definition.data && <TemplateStatusBadge status={definition.data.status} />}
            {isDraft && definition.data && <Badge>v{definition.data.version} (draft)</Badge>}
            {!isDraft && detail.data?.versions.find((v) => v.version === mode)?.verified && <Badge tone="success"><BadgeCheck className="size-3" />verified</Badge>}
            {dirty && <Badge tone="warning">unsaved</Badge>}
          </div>
          <div className="text-xs text-muted">{form.engine}</div>
        </div>
        <Select value={String(mode)} onChange={(e) => setMode(e.target.value === 'draft' ? 'draft' : Number(e.target.value))} className="ml-4 h-8 w-44 text-xs">
          {detail.data?.summary.hasDraft && <option value="draft">Draft</option>}
          {detail.data?.versions.map((v) => <option key={v.version} value={v.version}>v{v.version} · {v.status.toLowerCase()}{v.verified ? ' · ✓ verified' : ''}</option>)}
        </Select>
        <div className="ml-auto flex items-center gap-2">
          {(detail.data?.versions.length ?? 0) >= 2 && (
            <Button variant="ghost" icon={<GitCompare className="size-4" />} onClick={() => setComparing(true)}>Compare</Button>
          )}
          {!isDraft && typeof mode === 'number' && (
            <a href={api.exportUrl(name, mode)} download>
              <Button variant="ghost" icon={<Download className="size-4" />}>Export</Button>
            </a>
          )}
          {isDraft ? (
            <>
              <ConfirmButton size="md" icon={<Trash2 className="size-4" />} loading={discard.isPending} confirmLabel="Discard draft?" onConfirm={() => discard.mutate()}>Discard</ConfirmButton>
              <Button icon={<Save className="size-4" />} loading={save.isPending} disabled={!dirty} onClick={() => save.mutate()}>Save draft</Button>
              <Button variant="primary" icon={<Rocket className="size-4" />} loading={publish.isPending} disabled={errorCount > 0} onClick={() => publish.mutate()}
                title={errorCount > 0 ? 'Fix validation errors first' : undefined}>
                Publish
              </Button>
            </>
          ) : (
            <>
              {!detail.data?.summary.hasDraft && detail.data?.versions.length === 1 && (
                <ConfirmButton size="md" icon={<Trash2 className="size-4" />} confirmLabel="Delete template?" onConfirm={() => remove.mutate()}>Delete</ConfirmButton>
              )}
              {definition.data?.status === 'PUBLISHED' && (
                <Button variant="ghost" icon={<Archive className="size-4" />} loading={deprecate.isPending} onClick={() => deprecate.mutate()}>Deprecate</Button>
              )}
              <Button variant="primary" icon={<Pencil className="size-4" />} loading={editVersion.isPending}
                disabled={detail.data?.summary.hasDraft} title={detail.data?.summary.hasDraft ? 'A draft already exists' : undefined}
                onClick={() => editVersion.mutate()}>
                Edit as new draft
              </Button>
            </>
          )}
        </div>
      </div>
      {actionError && <div className="px-6 pt-3"><ErrorBox error={actionError} /></div>}
      {comparing && detail.data && <DiffModal name={name} versions={detail.data.versions} onClose={() => setComparing(false)} />}
      {readOnly && (
        <div className="border-b border-line bg-info-soft px-6 py-2 text-xs text-info">
          Published versions are immutable. Use <b>Edit as new draft</b> to change it - pipelines keep using this version until you switch them.
        </div>
      )}

      {/* ---------- 3 panes ---------- */}
      <div className="grid min-h-0 flex-1 grid-cols-1 gap-4 overflow-y-auto p-4 xl:grid-cols-[300px_minmax(0,1fr)_460px] xl:overflow-hidden">
        {/* left: details + inputs */}
        <Card className="xl:overflow-y-auto">
          <CardHeader title="Details & inputs" subtitle="What the template is and what it accepts" />
          <div className="space-y-4 p-4">
            <Field label="Description">
              <Input value={form.description ?? ''} disabled={readOnly} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            </Field>
            <Field label="Category">
              <Select value={form.category ?? ''} disabled={readOnly} onChange={(e) => setForm({ ...form, category: e.target.value })}>
                {['Build', 'Dockerfile', 'Docker', 'Compose', 'Run', 'Check', 'Other'].map((c) => <option key={c}>{c}</option>)}
              </Select>
            </Field>
            <div>
              <div className="mb-2 text-xs font-medium">Inputs</div>
              <InputsEditor inputs={form.inputs} readOnly={readOnly} onChange={(inputs) => setForm({ ...form, inputs })} />
            </div>
          </div>
        </Card>

        {/* middle: engine body form */}
        <Card className="xl:overflow-y-auto">
          <CardHeader
            title={engine.data ? `${engine.data.name} settings` : 'Settings'}
            subtitle="Form generated from the engine's schema"
            actions={isDraft && liveReport && (
              <button onClick={() => setTab('validate')} className="cursor-pointer">
                {liveReport.valid
                  ? <Badge tone="success"><ShieldCheck className="size-3" />valid</Badge>
                  : <Badge tone="danger">{errorCount} error{errorCount === 1 ? '' : 's'}</Badge>}
              </button>
            )}
          />
          <div className="p-4">
            {engine.data
              ? <SchemaForm schema={engine.data.bodySchema} uiSchema={engine.data.uiSchema} value={form.body} readOnly={readOnly} onChange={(body) => setForm({ ...form, body })} />
              : <Spinner />}
          </div>
        </Card>

        {/* right: guidelines / preview / validate / run */}
        <Card className="flex flex-col xl:overflow-hidden">
          <Tabs value={tab} onChange={setTab} tabs={[
            { id: 'guide', label: <><BookOpen className="size-3.5" />Guidelines</> },
            { id: 'preview', label: <><Eye className="size-3.5" />Preview</> },
            { id: 'validate', label: <><ShieldCheck className="size-3.5" />Validate{isDraft && errorCount > 0 && <span className="rounded-full bg-danger px-1.5 text-[10px] text-white">{errorCount}</span>}</> },
            { id: 'run', label: <><Play className="size-3.5" />Run once</> },
            { id: 'tests', label: <><FlaskConical className="size-3.5" />Tests</> },
          ]} />
          <div className="min-h-0 flex-1 overflow-y-auto p-4">
            {tab === 'guide' && (engine.data ? <div className="markdown"><Markdown>{engine.data.guidelines}</Markdown></div> : <Spinner />)}
            {tab === 'preview' && (
              <PreviewPanel name={name} isDraft={isDraft} inputs={form.inputs} sample={sample} setSample={setSample}
                projectDir={projectDir} setProjectDir={setProjectDir} beforeRun={saveIfDirty} />
            )}
            {tab === 'validate' && (
              isDraft
                ? <ValidationList report={liveReport} />
                : <p className="text-sm text-muted">Published versions passed validation when they were published.</p>
            )}
            {tab === 'tests' && <TestsPanel name={name} version={isDraft ? 'draft' : (mode as number)} />}
            {tab === 'run' && (
              <RunPanel name={name} version={isDraft ? 'draft' : String(mode)} inputs={form.inputs} sample={sample} setSample={setSample}
                projectDir={projectDir} setProjectDir={setProjectDir} beforeRun={saveIfDirty} />
            )}
          </div>
        </Card>
      </div>
    </div>
  )
}

// ---------------------------------------------------------------------------

function PreviewPanel({ name, isDraft, ...props }: SampleProps & { name: string; isDraft: boolean }) {
  const [result, setResult] = useState<PreviewResponse>()
  const preview = useMutation({
    mutationFn: async () => { await props.beforeRun(); return api.previewDraft(name, props.sample, { projectDir: props.projectDir }) },
    onSuccess: setResult,
  })
  if (!isDraft) return <p className="text-sm text-muted">Preview renders the draft. Switch to the draft, or use <b>Run once</b> to execute this version.</p>
  return (
    <div className="space-y-4">
      <SampleValues {...props} />
      <Button variant="primary" icon={<Eye className="size-4" />} loading={preview.isPending} onClick={() => preview.mutate()}>Render preview</Button>
      <ErrorBox error={preview.error} />
      {result && (
        <div className="space-y-3">
          <Section title="Rendered script">
            <CodeEditor value={String(result.rendered.script ?? '')} language="shell" readOnly height={160} />
          </Section>
          <Section title="Other settings">
            <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-xs">
              {Object.entries(result.rendered).filter(([k]) => k !== 'script').map(([k, v]) => (
                <div key={k} className="contents"><dt className="text-muted">{k}</dt><dd className="break-all font-mono">{JSON.stringify(v)}</dd></div>
              ))}
            </dl>
          </Section>
          <Section title="Rendered checks"><ValidationList report={result.validation} /></Section>
        </div>
      )}
    </div>
  )
}

function RunPanel({ name, version, ...props }: SampleProps & { name: string; version: string }) {
  const [runId, setRunId] = useState<string>()
  const start = useMutation({
    mutationFn: async () => { await props.beforeRun(); return api.startStepRun(name, version, props.sample, { projectDir: props.projectDir }) },
    onSuccess: (r) => setRunId(r.id),
  })
  return (
    <div className="space-y-4">
      <SampleValues {...props} />
      <div className="flex items-center gap-2">
        <Button variant="primary" icon={<Play className="size-4" />} loading={start.isPending} onClick={() => start.mutate()}>
          Run {version === 'draft' ? 'draft' : `v${version}`}
        </Button>
        <span className="text-xs text-muted">Creates one Step Run - the smallest unit of work.</span>
      </div>
      <ErrorBox error={start.error} />
      {runId && <StepRunViewer id={runId} />}
    </div>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <div className={cx('mb-1.5 text-xs font-medium text-muted')}>{title}</div>
      {children}
    </div>
  )
}
