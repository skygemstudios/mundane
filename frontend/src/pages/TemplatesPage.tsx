import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FileCode2, Plus, Search, Upload } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import { Badge, Button, Card, EmptyState, ErrorBox, Field, Input, Modal, PageHeader, Select, Spinner, Textarea } from '../components/ui'
import { defaultsFromSchema } from '../lib/schema'
import { engineIcon } from '../components/engineIcons'

export function TemplatesPage() {
  const [params, setParams] = useSearchParams()
  const [q, setQ] = useState('')
  const [engine, setEngine] = useState('')
  const engines = useQuery({ queryKey: ['engines'], queryFn: api.engines })
  const filter = { q: q.trim() || undefined, engine: engine || undefined }
  const { data, isLoading, error } = useQuery({ queryKey: ['templates', filter], queryFn: () => api.templates(filter) })
  const newFor = params.get('new')

  return (
    <div className="mx-auto max-w-6xl px-8 py-8">
      <PageHeader
        title="Templates"
        subtitle="Reusable, versioned steps. Each one is built on an engine - command, file, Docker build / run, compose or check."
        actions={<>
          <Button icon={<Upload className="size-4" />} onClick={() => setParams({ import: '' })}>Import YAML</Button>
          <Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setParams({ new: '' })}>New template</Button>
        </>}
      />
      <div className="mb-4 flex gap-2">
        <div className="relative max-w-sm flex-1">
          <Search className="pointer-events-none absolute top-2.5 left-3 size-4 text-muted" />
          <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search templates" className="pl-9" />
        </div>
        <Select value={engine} onChange={(e) => setEngine(e.target.value)} className="w-48">
          <option value="">All engines</option>
          {engines.data?.map((e) => <option key={e.id} value={e.id}>{e.name}</option>)}
        </Select>
      </div>
      <ErrorBox error={error} />
      {isLoading && <Spinner />}
      {data && data.length === 0 && (
        <EmptyState icon={<FileCode2 className="size-5" />} title="No templates found"
          action={<Button variant="primary" icon={<Plus className="size-4" />} onClick={() => setParams({ new: '' })}>Create one</Button>}>
          Templates wrap one action - e.g. "maven-build" runs <code>./mvnw clean install</code>.
        </EmptyState>
      )}
      {data && data.length > 0 && (
        <Card className="overflow-hidden">
          <table className="w-full text-sm">
            <thead className="bg-surface-2/60 text-left text-xs text-muted">
              <tr><th className="px-4 py-2.5 font-medium">Name</th><th className="px-4 py-2.5 font-medium">Engine</th><th className="px-4 py-2.5 font-medium">Category</th><th className="px-4 py-2.5 font-medium">Version</th></tr>
            </thead>
            <tbody className="divide-y divide-line">
              {data.map((t) => (
                <tr key={t.name} className="hover:bg-surface-2/50">
                  <td className="px-4 py-3">
                    <Link to={`/templates/${t.name}`} className="font-medium hover:text-accent">{t.name}</Link>
                    {t.description && <div className="text-xs text-muted">{t.description}</div>}
                  </td>
                  <td className="px-4 py-3"><Badge tone="accent">{t.engine}</Badge></td>
                  <td className="px-4 py-3 text-muted">{t.category ?? '–'}</td>
                  <td className="px-4 py-3">
                    <div className="flex gap-1.5">
                      {t.latestVersion ? <Badge tone="success">v{t.latestVersion}</Badge> : <Badge>unpublished</Badge>}
                      {t.hasDraft && <Badge tone="warning">draft</Badge>}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}
      <NewTemplateModal open={newFor !== null} initialEngine={newFor ?? ''} onClose={() => setParams({})} />
      {params.get('import') !== null && <ImportModal onClose={() => setParams({})} />}
    </div>
  )
}

function NewTemplateModal({ open, initialEngine, onClose }: { open: boolean; initialEngine: string; onClose: () => void }) {
  const navigate = useNavigate()
  const client = useQueryClient()
  const engines = useQuery({ queryKey: ['engines'], queryFn: api.engines, enabled: open })
  const [name, setName] = useState('')
  const [engine, setEngine] = useState(initialEngine)
  const [category, setCategory] = useState('Build')
  const [description, setDescription] = useState('')

  useEffect(() => {
    if (open) setEngine(initialEngine)
  }, [open, initialEngine])

  const create = useMutation({
    mutationFn: async () => {
      const descriptor = await api.engine(engine)
      return api.createTemplate({ name, engine, category, description, inputs: [], body: defaultsFromSchema(descriptor.bodySchema) })
    },
    onSuccess: (t) => {
      client.invalidateQueries({ queryKey: ['templates'] })
      navigate(`/templates/${t.name}`)
    },
  })
  const fieldError = (f: string) => (create.error as { errors?: { field: string; message: string }[] })?.errors?.find((e) => e.field === f)?.message
  const chosen = engines.data?.find((e) => e.id === engine)

  return (
    <Modal open={open} onClose={onClose} size="lg" title={chosen ? `New ${chosen.name} template` : 'New template - what should it do?'}
      footer={chosen ? <>
        <Button variant="ghost" className="mr-auto" onClick={() => setEngine('')}>Back</Button>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
        <Button variant="primary" loading={create.isPending} onClick={() => create.mutate()}>Create draft</Button>
      </> : <Button variant="ghost" onClick={onClose}>Cancel</Button>}>
      {!chosen ? (
        <div className="grid gap-3 sm:grid-cols-2">
          {engines.isLoading && <Spinner />}
          {engines.data?.map((e) => (
            <button key={e.id} onClick={() => setEngine(e.id)}
              className="flex cursor-pointer items-start gap-3 rounded-xl border border-line p-4 text-left transition hover:border-accent/60 hover:bg-accent-soft/40">
              <div className="grid size-9 shrink-0 place-items-center rounded-lg bg-accent-soft text-accent">{engineIcon(e.id)}</div>
              <div className="min-w-0">
                <div className="text-sm font-semibold">{e.name}</div>
                <div className="mt-0.5 text-xs text-muted">{e.description}</div>
              </div>
            </button>
          ))}
        </div>
      ) : (
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-lg bg-surface-2/60 p-3">
            <div className="grid size-8 shrink-0 place-items-center rounded-lg bg-accent-soft text-accent">{engineIcon(chosen.id, 'size-4')}</div>
            <div className="text-xs text-muted">{chosen.description} The editor's <b>Guidelines</b> tab explains its fields.</div>
          </div>
          <Field label="Name" required hint="lower-case kebab-case, e.g. maven-build" error={fieldError('name')}>
            <Input autoFocus value={name} onChange={(e) => setName(e.target.value)} placeholder="maven-build" className="font-mono" />
          </Field>
          <Field label="Category">
            <Select value={category} onChange={(e) => setCategory(e.target.value)}>
              {['Build', 'Dockerfile', 'Docker', 'Compose', 'Run', 'Check', 'Other'].map((c) => <option key={c}>{c}</option>)}
            </Select>
          </Field>
          <Field label="Description">
            <Input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="What does this step do?" />
          </Field>
          {create.error && !fieldError('name') ? <ErrorBox error={create.error} /> : null}
        </div>
      )}
    </Modal>
  )
}

function ImportModal({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const client = useQueryClient()
  const [yaml, setYaml] = useState('')
  const importTemplate = useMutation({
    mutationFn: () => api.importTemplate(yaml),
    onSuccess: (t) => {
      client.invalidateQueries({ queryKey: ['templates'] })
      navigate(`/templates/${t.name}`)
    },
  })
  const readFile = async (file: File | undefined) => { if (file) setYaml(await file.text()) }

  return (
    <Modal open wide onClose={onClose} title="Import template from YAML"
      footer={<>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
        <Button variant="primary" loading={importTemplate.isPending} disabled={!yaml.trim()} onClick={() => importTemplate.mutate()}>Import as draft</Button>
      </>}>
      <div className="space-y-3">
        <p className="text-sm text-muted">Paste an exported template or choose a <code>.yaml</code> file. It is imported as a new draft (next version if the template already exists).</p>
        <input type="file" accept=".yaml,.yml" onChange={(e) => readFile(e.target.files?.[0])} className="text-sm text-muted file:mr-3 file:rounded-lg file:border file:border-line file:bg-surface file:px-3 file:py-1.5 file:text-sm file:text-fg" />
        <Textarea rows={14} value={yaml} onChange={(e) => setYaml(e.target.value)} placeholder={'name: maven-build\nengine: command@1\n...'} className="font-mono text-[12px]" />
        <ErrorBox error={importTemplate.error} />
      </div>
    </Modal>
  )
}
