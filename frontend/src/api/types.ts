export type Severity = 'ERROR' | 'WARNING' | 'INFO'

export interface ValidationIssue {
  severity: Severity
  field: string | null
  line: number | null
  message: string
  hint: string | null
}

export interface ValidationReport {
  valid: boolean
  issues: ValidationIssue[]
}

export type InputType = 'STRING' | 'NUMBER' | 'BOOLEAN' | 'ENUM' | 'PORT' | 'PATH' | 'LIST' | 'MAP'
export const INPUT_TYPES: InputType[] = ['STRING', 'NUMBER', 'BOOLEAN', 'ENUM', 'PORT', 'PATH', 'LIST', 'MAP']

export interface InputDefinition {
  name: string
  type: InputType
  defaultValue: unknown
  required: boolean
  description?: string | null
  pattern?: string | null
  options?: string[] | null
}

export interface SystemHealth {
  status: string
  version: string
}

export interface SystemInfo {
  dataDirectory: string
  operatingSystem: string
  javaVersion: string
  availableShells: string[]
  dockerReachable: boolean
}

export interface EngineSummary {
  id: string
  name: string
  version: number
  description: string
}

export interface JsonSchema {
  type?: string | string[]
  title?: string
  description?: string
  enum?: string[]
  default?: unknown
  minimum?: number
  items?: JsonSchema
  properties?: Record<string, JsonSchema>
  required?: string[]
  additionalProperties?: JsonSchema | boolean
}

export interface EngineDescriptor extends EngineSummary {
  bodySchema: JsonSchema
  uiSchema: Record<string, unknown>
  guidelines: string
  exampleTemplate: string
  successRule: string
}

export type TemplateStatus = 'DRAFT' | 'PUBLISHED' | 'DEPRECATED'

export interface TemplateDefinition {
  name: string
  version: number
  engine: string
  description: string | null
  category: string | null
  status: TemplateStatus
  inputs: InputDefinition[]
  body: Record<string, unknown>
  createdAt: string
  updatedAt: string
}

export interface TemplateSummary {
  name: string
  engine: string
  description: string | null
  category: string | null
  latestVersion: number | null
  hasDraft: boolean
}

export interface TemplateVersionInfo {
  version: number
  status: TemplateStatus
  publishedAt: string
  verified: boolean
}

export interface TemplateDetail {
  summary: TemplateSummary
  versions: TemplateVersionInfo[]
}

export interface TemplateDiff {
  name: string
  fromVersion: number
  toVersion: number
  unifiedDiff: string
}

export interface DraftPayload {
  engine: string
  description: string | null
  category: string | null
  inputs: InputDefinition[]
  body: Record<string, unknown>
}

export interface PreviewResponse {
  rendered: Record<string, unknown>
  validation: ValidationReport
}

export type StepRunStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'TIMED_OUT' | 'CANCELLED'

export interface StepRunCreated {
  id: string
  status: StepRunStatus
}

export interface StepRunDetail {
  id: string
  templateName: string
  templateVersion: string
  engine: string
  status: StepRunStatus
  exitCode: number | null
  startedAt: string | null
  finishedAt: string | null
  durationMillis: number | null
  rendered: Record<string, unknown>
  message: string | null
}

export interface StepRunEvent {
  type: 'LOG' | 'STATUS'
  timestamp: string
  stream: 'stdout' | 'stderr' | null
  line: string | null
  status: StepRunStatus | null
}

export interface FileSystemEntry {
  name: string
  path: string
  directory: boolean
}

export interface BrowseResponse {
  path: string
  parent: string | null
  entries: FileSystemEntry[]
}

export interface InspectResponse {
  path: string
  exists: boolean
  markers: string[]
  suggestedVars: Record<string, string>
}

// ---------- pipelines & runs ----------

export type RunStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | 'SKIPPED'

export interface PipelineVariable {
  name: string
  defaultValue: string | null
  required: boolean
  description: string | null
}

export interface PipelineStep {
  name: string
  template: string
  version: string
  inputs: Record<string, unknown>
  vars: Record<string, string>
  continueOnError: boolean
  timeoutSeconds: number | null
}

export interface PipelineDefinition {
  id: string
  name: string
  description: string | null
  variables: PipelineVariable[]
  steps: PipelineStep[]
  createdAt: string
  updatedAt: string
}

export interface PipelineSummary {
  id: string
  name: string
  description: string | null
  stepTemplates: string[]
  lastRunStatus: RunStatus | null
  lastRunAt: string | null
  lastRunId: string | null
  updatedAt: string
}

export interface DryRunStep {
  index: number
  name: string
  template: string
  version: string
  engine: string | null
  rendered: Record<string, unknown>
  validation: ValidationReport
}

export interface DryRunResponse {
  valid: boolean
  variables: Record<string, unknown>
  pipeline: ValidationReport
  steps: DryRunStep[]
}

export interface RunCreated {
  id: string
  pipelineId: string
  pipelineName: string
  status: RunStatus
}

export interface RunStepDetail {
  index: number
  name: string
  template: string
  version: string
  status: RunStatus
  exitCode: number | null
  startedAt: string | null
  finishedAt: string | null
  message: string | null
}

export interface RunDetail {
  id: string
  pipelineId: string
  pipelineName: string
  status: RunStatus
  variables: Record<string, unknown>
  startedAt: string
  finishedAt: string | null
  durationMillis: number | null
  steps: RunStepDetail[]
  message: string | null
  rerunOf: string | null
  projectId: string | null
  projectName: string | null
}

export interface RunSummary {
  id: string
  pipelineId: string
  pipelineName: string
  status: RunStatus
  startedAt: string
  finishedAt: string | null
  durationMillis: number | null
  stepCount: number
  failedStep: string | null
  projectId: string | null
  projectName: string | null
}

export interface RunEvent {
  type: 'RUN_STATUS' | 'STEP_STATUS' | 'LOG'
  timestamp: string
  stepIndex: number | null
  status: RunStatus | null
  stream: 'stdout' | 'stderr' | 'system' | null
  line: string | null
}

// ---------- docker ----------

export interface DockerStatus {
  available: boolean
  clientVersion: string | null
  serverVersion: string | null
  message: string
}

export interface ContainerInfo {
  id: string
  name: string
  image: string
  state: string
  status: string
  ports: string
  createdAt: string
  composeProject: string | null
  composeService: string | null
  networks: string
}

export interface ContainerDetails {
  id: string
  name: string
  image: string
  state: string
  health: string | null
  exitCode: number | null
  createdAt: string
  startedAt: string
  finishedAt: string
  restartPolicy: string
  restartCount: number
  command: string
  ports: string[]
  networks: string[]
  mounts: string[]
  envNames: string[]
  labels: Record<string, string>
}

export interface ImageInfo {
  id: string
  repository: string
  tag: string
  size: string
  createdSince: string
}

export interface ValidatorInfo {
  format: string
  description: string
  tool: string | null
  available: boolean
}

// ---------- template tests ----------

export interface TestExpectations {
  status?: StepRunStatus | null
  exitCode?: number | null
  fileExists?: string[] | null
  fileContains?: Record<string, string> | null
  syntaxValid?: boolean | null
  imageExists?: string | null
  containerRunning?: string | null
  http?: { url: string; status: number } | null
  logContains?: string[] | null
}

export interface TemplateTestCase {
  name: string
  projectDir?: string | null
  inputs?: Record<string, unknown> | null
  vars?: Record<string, string> | null
  expect: TestExpectations
  cleanup?: { containers?: string[]; images?: string[] } | null
}

export type TestRunStatus = 'PENDING' | 'RUNNING' | 'PASSED' | 'FAILED'

export interface TestCaseResult {
  index: number
  name: string
  status: TestRunStatus
  durationMillis: number | null
  failures: string[]
}

export interface TestRunDetail {
  id: string
  templateName: string
  version: string
  status: TestRunStatus
  startedAt: string
  finishedAt: string | null
  results: TestCaseResult[]
}

export interface TestRunEvent {
  type: 'CASE_STATUS' | 'LOG' | 'RUN_STATUS'
  timestamp: string
  caseIndex: number | null
  status: TestRunStatus | null
  line: string | null
}

// ---------- projects ----------

export interface RequiredVariable {
  name: string
  description: string | null
  defaultValue: string | null
  usedBy: string[]
}

export interface ProjectVariable {
  name: string
  value: string | null
  defaultValue: string | null
  description: string | null
  usedBy: string[]
  pipelineIds: string[]
  detectedFrom: string | null
  missing: boolean
}

export interface ProjectPipeline {
  id: string
  name: string | null
  stepCount: number
  missingVariables: string[]
  ready: boolean
  lastRunStatus: RunStatus | null
  lastRunAt: string | null
  lastRunId: string | null
}

export interface ProjectDetail {
  id: string
  name: string
  description: string | null
  pipelines: ProjectPipeline[]
  variables: ProjectVariable[]
  ready: boolean
  lastRunStatus: RunStatus | null
  lastRunAt: string | null
  lastRunId: string | null
  createdAt: string
  updatedAt: string
}

export interface ProjectPayload {
  name: string
  description: string | null
  pipelineIds: string[]
  variables: Record<string, string>
}

// ---------- running apps ----------

export type AppKind = 'SPRING_BOOT' | 'REACT' | 'JAVA' | 'NODE' | 'OTHER'

export interface LocalApp {
  id: string
  kind: AppKind
  source: 'PROCESS' | 'DOCKER'
  name: string
  framework: string | null
  ports: number[]
  url: string | null
  health: string | null
  pid: number | null
  uptime: string | null
  workingDir: string | null
  command: string | null
  containerName: string | null
  image: string | null
  projectId: string | null
  projectName: string | null
  self: boolean
  stoppable: boolean
  /** apps this one talks to */
  links: AppLink[]
}

export interface AppLink {
  targetId: string
  /** how Mundane knows, e.g. "nginx proxy /api/" */
  via: string
  /** an open connection exists right now */
  live: boolean
}

export interface PortStatus {
  port: number
  available: boolean
  usedBy: string | null
  kind: 'PROCESS' | 'CONTAINER' | 'PROJECT' | 'SELF' | null
}
