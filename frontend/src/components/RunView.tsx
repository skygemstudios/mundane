import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Circle, Loader2, MinusCircle, XCircle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { RunEvent, RunStatus } from '../api/types'
import { LogConsole } from './LogConsole'
import { RunStatusBadge } from './StatusBadge'
import { cx } from './ui'

export const TERMINAL_RUN: RunStatus[] = ['SUCCEEDED', 'FAILED', 'CANCELLED']

/** Live view of a pipeline run: step list with statuses + the log of the selected step (Server-Sent Events). */
export function RunView({ runId, onFinished, logHeight = '60vh' }: { runId: string; onFinished?: (status: RunStatus) => void; logHeight?: number | string }) {
  const client = useQueryClient()
  const detail = useQuery({ queryKey: ['run', runId], queryFn: () => api.run(runId) })
  const [status, setStatus] = useState<RunStatus>('RUNNING')
  const [stepStatus, setStepStatus] = useState<Record<number, RunStatus>>({})
  const [logs, setLogs] = useState<RunEvent[]>([])
  const [selected, setSelected] = useState<number>()
  const [current, setCurrent] = useState(0)

  useEffect(() => {
    setLogs([])
    setStepStatus({})
    const source = new EventSource(api.runStreamUrl(runId))
    const handle = (msg: MessageEvent) => {
      const event = JSON.parse(msg.data) as RunEvent
      if (event.type === 'LOG') setLogs((l) => [...l, event])
      if (event.type === 'STEP_STATUS' && event.stepIndex != null && event.status) {
        setStepStatus((s) => ({ ...s, [event.stepIndex!]: event.status! }))
        if (event.status === 'RUNNING' || event.status === 'FAILED') setCurrent(event.stepIndex)
      }
      if (event.type === 'RUN_STATUS' && event.status) {
        setStatus(event.status)
        if (TERMINAL_RUN.includes(event.status)) {
          source.close()
          client.invalidateQueries({ queryKey: ['run', runId] })
          client.invalidateQueries({ queryKey: ['runs'] })
          client.invalidateQueries({ queryKey: ['pipelines'] })
          onFinished?.(event.status)
        }
      }
    }
    ;['run_status', 'step_status', 'log'].forEach((t) => source.addEventListener(t, handle))
    source.onerror = () => source.close()
    return () => source.close()
  }, [runId, client, onFinished])

  const steps = detail.data?.steps ?? []
  const shown = selected ?? current

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2 text-xs text-muted">
        <RunStatusBadge status={status} />
        {detail.data?.message && TERMINAL_RUN.includes(status) && <span>{detail.data.message}</span>}
        {detail.data?.durationMillis != null && TERMINAL_RUN.includes(status) && <span>· {formatDuration(detail.data.durationMillis)}</span>}
      </div>
      <div className="grid gap-3 lg:grid-cols-[minmax(240px,300px)_minmax(0,1fr)]">
      <ol className="h-fit divide-y divide-line overflow-hidden rounded-lg border border-line">
        {steps.map((step) => {
          const s = stepStatus[step.index] ?? step.status
          return (
            <li key={step.index}>
              <button onClick={() => setSelected(step.index)}
                className={cx('flex w-full items-center gap-3 px-3 py-2.5 text-left text-sm transition cursor-pointer',
                  shown === step.index ? 'bg-accent-soft' : 'hover:bg-surface-2')}>
                <StepIcon status={s} />
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-medium">{step.name}</span>
                  <span className="block truncate text-[11px] text-muted">
                    {step.message && s !== 'RUNNING' && s !== 'PENDING' ? step.message : `${step.template}@${step.version}`}
                  </span>
                </span>
              </button>
            </li>
          )
        })}
      </ol>
      <LogConsole events={logs.filter((l) => l.stepIndex === shown)} height={logHeight}
        title={steps[shown] ? `Step ${shown + 1}: ${steps[shown].name}` : undefined} />
      </div>
    </div>
  )
}

export function StepIcon({ status }: { status: RunStatus }) {
  switch (status) {
    case 'RUNNING': return <Loader2 className="size-4 shrink-0 animate-spin text-info" />
    case 'SUCCEEDED': return <CheckCircle2 className="size-4 shrink-0 text-success" />
    case 'FAILED': return <XCircle className="size-4 shrink-0 text-danger" />
    case 'CANCELLED':
    case 'SKIPPED': return <MinusCircle className="size-4 shrink-0 text-muted" />
    default: return <Circle className="size-4 shrink-0 text-muted/50" />
  }
}

export function formatDuration(ms: number) {
  if (ms < 1000) return `${ms} ms`
  const s = Math.round(ms / 1000)
  return s < 60 ? `${s}s` : `${Math.floor(s / 60)}m ${s % 60}s`
}
