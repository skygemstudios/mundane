import type {
  PortStatus,
  LocalApp,
  ContainerDetails,
  ProjectDetail, ProjectPayload, RequiredVariable,
  ContainerInfo, DockerStatus, DryRunResponse, ImageInfo, RunDetail, RunSummary, TemplateTestCase, TestRunDetail, ValidatorInfo,
  PipelineStep,
  BrowseResponse, DraftPayload, EngineDescriptor, EngineSummary, InputDefinition, InspectResponse,
  PipelineDefinition, PipelineSummary, PreviewResponse, RunCreated, StepRunCreated, StepRunDetail, SystemHealth, SystemInfo, TemplateDefinition,
  TemplateDetail, TemplateDiff, TemplateSummary, TemplateVersionInfo, ValidationReport,
} from './types'

export interface FieldError {
  field: string
  message: string
}

export class ApiError extends Error {
  status: number
  title: string
  errors: FieldError[]

  constructor(status: number, title: string, detail: string, errors: FieldError[] = []) {
    super(detail || title)
    this.status = status
    this.title = title
    this.errors = errors
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`/api${path}`, {
    ...init,
    headers: { ...(init?.body ? { 'Content-Type': 'application/json' } : {}), ...init?.headers },
  })
  if (!res.ok) {
    let problem: { title?: string; detail?: string; errors?: FieldError[] } = {}
    try {
      problem = await res.json()
    } catch {
      /* not a problem+json body */
    }
    throw new ApiError(res.status, problem.title ?? res.statusText, problem.detail ?? '', problem.errors ?? [])
  }
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

async function requestText(path: string): Promise<string> {
  const res = await fetch(`/api${path}`)
  if (!res.ok) throw new ApiError(res.status, res.statusText, await res.text())
  return res.text()
}

const post = (body?: unknown): RequestInit => ({ method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) })
const put = (body: unknown): RequestInit => ({ method: 'PUT', body: JSON.stringify(body) })
const del: RequestInit = { method: 'DELETE' }
const e = encodeURIComponent

export const api = {
  health: () => request<SystemHealth>('/system/health'),
  info: () => request<SystemInfo>('/system/info'),

  engines: () => request<EngineSummary[]>('/engines'),
  engine: (id: string) => request<EngineDescriptor>(`/engines/${e(id)}`),
  validateWithEngine: (id: string, inputs: InputDefinition[], body: Record<string, unknown>) =>
    request<ValidationReport>(`/engines/${e(id)}/validate`, post({ inputs, body })),

  templates: (q?: { engine?: string; category?: string; q?: string }) => {
    const params = new URLSearchParams(Object.entries(q ?? {}).filter(([, v]) => v) as [string, string][])
    return request<TemplateSummary[]>(`/templates${params.size ? `?${params}` : ''}`)
  },
  createTemplate: (payload: DraftPayload & { name: string }) => request<TemplateDefinition>('/templates', post(payload)),
  template: (name: string) => request<TemplateDetail>(`/templates/${e(name)}`),
  deleteTemplate: (name: string) => request<void>(`/templates/${e(name)}`, del),

  draft: (name: string) => request<TemplateDefinition>(`/templates/${e(name)}/draft`),
  saveDraft: (name: string, payload: DraftPayload) => request<TemplateDefinition>(`/templates/${e(name)}/draft`, put(payload)),
  discardDraft: (name: string) => request<void>(`/templates/${e(name)}/draft`, del),
  validateDraft: (name: string) => request<ValidationReport>(`/templates/${e(name)}/draft/validate`, post()),
  previewDraft: (name: string, inputs: Record<string, unknown>, vars: Record<string, unknown>) =>
    request<PreviewResponse>(`/templates/${e(name)}/draft/preview`, post({ inputs, vars })),
  publishDraft: (name: string) => request<TemplateDefinition>(`/templates/${e(name)}/draft/publish`, post()),

  versions: (name: string) => request<TemplateVersionInfo[]>(`/templates/${e(name)}/versions`),
  version: (name: string, v: number) => request<TemplateDefinition>(`/templates/${e(name)}/versions/${v}`),
  deprecateVersion: (name: string, v: number) => request<TemplateVersionInfo>(`/templates/${e(name)}/versions/${v}/deprecate`, post()),
  diff: (name: string, from: number, to: number) => request<TemplateDiff>(`/templates/${e(name)}/diff?from=${from}&to=${to}`),
  exportUrl: (name: string, v: number) => `/api/templates/${e(name)}/versions/${v}/export`,
  importTemplate: (yaml: string) => request<TemplateDefinition>('/templates/import', post({ yaml })),
  draftFromVersion: (name: string, v: number) => request<TemplateDefinition>(`/templates/${e(name)}/versions/${v}/draft`, post()),

  startStepRun: (templateName: string, version: string, inputs: Record<string, unknown>, vars: Record<string, unknown>) =>
    request<StepRunCreated>('/step-runs', post({ templateName, version, inputs, vars })),
  stepRun: (id: string) => request<StepRunDetail>(`/step-runs/${e(id)}`),
  cancelStepRun: (id: string) => request<void>(`/step-runs/${e(id)}/cancel`, post()),
  stepRunStreamUrl: (id: string) => `/api/step-runs/${e(id)}/stream`,

  projects: () => request<ProjectDetail[]>('/projects'),
  project: (id: string) => request<ProjectDetail>(`/projects/${e(id)}`),
  createProject: (payload: ProjectPayload) => request<ProjectDetail>('/projects', post(payload)),
  updateProject: (id: string, payload: ProjectPayload) => request<ProjectDetail>(`/projects/${e(id)}`, put(payload)),
  deleteProject: (id: string) => request<void>(`/projects/${e(id)}`, del),
  dryRunProject: (id: string, pipelineId: string) => request<DryRunResponse>(`/projects/${e(id)}/dry-run?pipeline=${e(pipelineId)}`, post()),
  deleteRuns: (ids: string[]) => request<{ deleted: string[]; skipped: { id: string; reason: string }[] }>('/runs/delete', post({ ids })),
  containerDetails: (id: string) => request<ContainerDetails>(`/docker/containers/${e(id)}`),
  runProject: (id: string, pipelineId: string) => request<RunCreated>(`/projects/${e(id)}/runs?pipeline=${e(pipelineId)}`, post()),
  pipelineVariables: (id: string) => request<RequiredVariable[]>(`/pipelines/${e(id)}/variables`),

  pipelines: () => request<PipelineSummary[]>('/pipelines'),
  pipeline: (id: string) => request<PipelineDefinition>(`/pipelines/${e(id)}`),
  createPipeline: (payload: { name: string; description?: string | null; steps: PipelineStep[] }) =>
    request<PipelineDefinition>('/pipelines', post(payload)),
  updatePipeline: (id: string, payload: { name: string; description: string | null; steps: PipelineStep[] }) =>
    request<PipelineDefinition>(`/pipelines/${e(id)}`, put(payload)),
  deletePipeline: (name: string) => request<void>(`/pipelines/${e(name)}`, del),
  duplicatePipeline: (name: string, newName: string) => request<PipelineDefinition>(`/pipelines/${e(name)}/duplicate`, post({ newName })),
  validatePipeline: (name: string) => request<ValidationReport>(`/pipelines/${e(name)}/validate`, post()),
  dryRunPipeline: (name: string, variables: Record<string, unknown>) => request<DryRunResponse>(`/pipelines/${e(name)}/dry-run`, post({ variables })),
  startPipelineRun: (name: string, variables: Record<string, unknown>) =>
    request<RunCreated>(`/pipelines/${e(name)}/runs`, post({ variables })),

  runs: (q?: { pipeline?: string; project?: string; status?: string; limit?: number }) => {
    const params = new URLSearchParams(Object.entries(q ?? {}).filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => [k, String(v)]))
    return request<RunSummary[]>(`/runs${params.size ? `?${params}` : ''}`)
  },
  run: (id: string) => request<RunDetail>(`/runs/${e(id)}`),
  stepLog: (id: string, index: number) => requestText(`/runs/${e(id)}/steps/${index}/log`),
  cancelRun: (id: string) => request<void>(`/runs/${e(id)}/cancel`, post()),
  rerun: (id: string, fromStep?: number) => request<RunCreated>(`/runs/${e(id)}/rerun${fromStep !== undefined ? `?fromStep=${fromStep}` : ''}`, post()),
  deleteRun: (id: string) => request<void>(`/runs/${e(id)}`, del),
  runStreamUrl: (id: string) => `/api/runs/${e(id)}/stream`,

  detect: (variables: string[], values: Record<string, string>) => request<Record<string, { value: string; source: string }>>('/detect', post({ variables, values })),
  checkPort: (port: number, project?: string) => request<PortStatus>(`/ports/${port}${project ? `?project=${e(project)}` : ''}`),
  suggestPorts: (near: number, project?: string) => request<PortStatus[]>(`/ports/suggestions?near=${near}&count=5${project ? `&project=${e(project)}` : ''}`),
  apps: (all: boolean) => request<LocalApp[]>(`/apps${all ? '?all=true' : ''}`),
  stopApp: (id: string) => request<void>(`/apps/${e(id)}/stop`, post()),
  dockerStatus: () => request<DockerStatus>('/docker/status'),
  containers: () => request<ContainerInfo[]>('/docker/containers?all=true'),
  containerAction: (id: string, action: 'start' | 'stop' | 'restart') => request<ContainerInfo>(`/docker/containers/${e(id)}/${action}`, post()),
  removeContainer: (id: string) => request<void>(`/docker/containers/${e(id)}`, del),
  containerLogsUrl: (id: string) => `/api/docker/containers/${e(id)}/logs/stream`,
  images: () => request<ImageInfo[]>('/docker/images'),
  removeImage: (id: string) => request<void>(`/docker/images/${e(id)}`, del),
  validators: () => request<ValidatorInfo[]>('/validators'),

  templateTests: (name: string) => request<TemplateTestCase[]>(`/templates/${e(name)}/tests`),
  saveTemplateTests: (name: string, tests: TemplateTestCase[]) => request<TemplateTestCase[]>(`/templates/${e(name)}/tests`, put({ tests })),
  runTemplateTests: (name: string, version: 'draft' | number) =>
    request<{ id: string; cases: number }>(version === 'draft' ? `/templates/${e(name)}/draft/tests/run` : `/templates/${e(name)}/versions/${version}/tests/run`, post()),
  testRun: (id: string) => request<TestRunDetail>(`/test-runs/${e(id)}`),
  testRunStreamUrl: (id: string) => `/api/test-runs/${e(id)}/stream`,

  browse: (path?: string) => request<BrowseResponse>(`/fs/browse${path ? `?path=${e(path)}` : ''}`),
  inspect: (path: string) => request<InspectResponse>('/fs/inspect', post({ path })),
}
