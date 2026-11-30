import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Circle, Loader2, Play, Save, XCircle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { parse, stringify } from 'yaml'
import { api } from '../api/client'
import type { TemplateTestCase, TestRunEvent, TestRunStatus } from '../api/types'
import { CodeEditor } from './CodeEditor'
import { Badge, Button, ErrorBox, cx } from './ui'

const EXAMPLE = `- name: Writes the expected file
  inputs: {}
  expect:
    status: SUCCEEDED
    fileContains:
      Dockerfile: "FROM "
    syntaxValid: true
`

/**
 * Test cases of a template, edited as YAML, and a runner that executes them in throw-away sandboxes.
 */
export function TestsPanel({ name, version }: { name: string; version: 'draft' | number }) {
  const client = useQueryClient()
  const tests = useQuery({ queryKey: ['template-tests', name], queryFn: () => api.templateTests(name) })
  const [text, setText] = useState('')
  const [parseError, setParseError] = useState<string>()
  useEffect(() => { if (tests.data) setText(tests.data.length ? stringify(tests.data.map(clean)) : EXAMPLE) }, [tests.data])

  const save = useMutation({
    mutationFn: async () => {
      let parsed: TemplateTestCase[]
      try {
        parsed = (parse(text) ?? []) as TemplateTestCase[]
        if (!Array.isArray(parsed)) throw new Error('The tests must be a YAML list (start each case with "- name: ...")')
        setParseError(undefined)
      } catch (e) {
        setParseError((e as Error).message)
        throw e
      }
      return api.saveTemplateTests(name, parsed)
    },
    onSuccess: (saved) => client.setQueryData(['template-tests', name], saved),
  })

  const [runId, setRunId] = useState<string>()
  const run = useMutation({
    mutationFn: async () => { await save.mutateAsync(); return api.runTemplateTests(name, version) },
    onSuccess: (r) => setRunId(r.id),
  })

  return (
    <div className="space-y-3">
      <p className="text-xs text-muted">
        Each case runs in an empty sandbox folder (or a copy of <code>projectDir</code>) that becomes <code>vars.projectDir</code>.
        Expectations: <code>status</code>, <code>exitCode</code>, <code>fileExists</code>, <code>fileContains</code>, <code>syntaxValid</code>,
        <code> imageExists</code>, <code>containerRunning</code>, <code>http</code>, <code>logContains</code>.
        All passing on a published version marks it <b>verified</b>.
      </p>
      <CodeEditor value={text} onChange={setText} language="yaml" height={220} />
      {parseError && <div className="text-xs text-danger">{parseError}</div>}
      <ErrorBox error={!parseError ? save.error ?? run.error : undefined} />
      <div className="flex gap-2">
        <Button size="sm" icon={<Save className="size-3.5" />} loading={save.isPending && !run.isPending} onClick={() => save.mutate()}>Save tests</Button>
        <Button size="sm" variant="primary" icon={<Play className="size-3.5" />} loading={run.isPending} onClick={() => run.mutate()}>
          Run tests on {version === 'draft' ? 'draft' : `v${version}`}
        </Button>
      </div>
      {runId && <TestRunView key={runId} id={runId} onDone={() => client.invalidateQueries({ queryKey: ['template', name] })} />}
    </div>
  )
}

function clean(t: TemplateTestCase) {
  const out: Record<string, unknown> = {}
  Object.entries(t).forEach(([k, v]) => { if (v !== null && v !== undefined) out[k] = k === 'expect' ? stripNulls(v as Record<string, unknown>) : v })
  return out
}

function stripNulls(o: Record<string, unknown>) {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== null && v !== undefined))
}

function TestRunView({ id, onDone }: { id: string; onDone: () => void }) {
  const detail = useQuery({ queryKey: ['test-run', id], queryFn: () => api.testRun(id) })
  const [status, setStatus] = useState<TestRunStatus>('RUNNING')
  const [cases, setCases] = useState<Record<number, TestRunStatus>>({})
  const [logs, setLogs] = useState<Record<number, string[]>>({})
  const client = useQueryClient()

  useEffect(() => {
    const source = new EventSource(api.testRunStreamUrl(id))
    const handle = (m: MessageEvent) => {
      const e = JSON.parse(m.data) as TestRunEvent
      if (e.type === 'CASE_STATUS' && e.caseIndex != null && e.status) setCases((c) => ({ ...c, [e.caseIndex!]: e.status! }))
      if (e.type === 'LOG' && e.caseIndex != null) setLogs((l) => ({ ...l, [e.caseIndex!]: [...(l[e.caseIndex!] ?? []), e.line ?? ''] }))
      if (e.type === 'RUN_STATUS' && e.status) {
        setStatus(e.status)
        source.close()
        client.invalidateQueries({ queryKey: ['test-run', id] })
        onDone()
      }
    }
    ;['case_status', 'log', 'run_status'].forEach((t) => source.addEventListener(t, handle))
    source.onerror = () => source.close()
    return () => source.close()
  }, [id, client, onDone])

  return (
    <div className="space-y-2">
      <div className="flex items-center gap-2 text-sm">
        <Badge tone={status === 'PASSED' ? 'success' : status === 'FAILED' ? 'danger' : 'info'}>{status.toLowerCase()}</Badge>
        {status === 'PASSED' && <span className="text-xs text-muted">All cases passed</span>}
      </div>
      <ul className="divide-y divide-line rounded-lg border border-line">
        {(detail.data?.results ?? []).map((r) => {
          const s = cases[r.index] ?? r.status
          const final = detail.data?.results[r.index]
          return (
            <li key={r.index} className="px-3 py-2">
              <details>
                <summary className="flex cursor-pointer items-center gap-2 text-sm">
                  {s === 'PASSED' ? <CheckCircle2 className="size-4 text-success" /> : s === 'FAILED' ? <XCircle className="size-4 text-danger" />
                    : s === 'RUNNING' ? <Loader2 className="size-4 animate-spin text-info" /> : <Circle className="size-4 text-muted/50" />}
                  <span className={cx('font-medium', s === 'FAILED' && 'text-danger')}>{r.name}</span>
                  {final?.durationMillis != null && <span className="ml-auto text-xs text-muted">{final.durationMillis} ms</span>}
                </summary>
                {final && final.failures.length > 0 && (
                  <ul className="mt-2 list-disc pl-6 text-xs text-danger">{final.failures.map((f, i) => <li key={i}>{f}</li>)}</ul>
                )}
                {(logs[r.index] ?? []).length > 0 && (
                  <pre className="mt-2 max-h-48 overflow-auto rounded bg-console p-2 font-mono text-[11px] text-console-fg">{logs[r.index].join('\n')}</pre>
                )}
              </details>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
