import { useQuery } from '@tanstack/react-query'
import { Square } from 'lucide-react'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { StepRunEvent, StepRunStatus } from '../api/types'
import { LogConsole } from './LogConsole'
import { RunStatusBadge } from './StatusBadge'
import { Button } from './ui'

const TERMINAL: StepRunStatus[] = ['SUCCEEDED', 'FAILED', 'TIMED_OUT', 'CANCELLED']

/** Follows a step run over Server-Sent Events. */
export function StepRunViewer({ id }: { id: string }) {
  const [events, setEvents] = useState<StepRunEvent[]>([])
  const [status, setStatus] = useState<StepRunStatus>('PENDING')
  const done = TERMINAL.includes(status)

  useEffect(() => {
    setEvents([])
    setStatus('PENDING')
    const source = new EventSource(api.stepRunStreamUrl(id))
    const onEvent = (msg: MessageEvent) => {
      const event = JSON.parse(msg.data) as StepRunEvent
      setEvents((prev) => [...prev, event])
      if (event.type === 'STATUS' && event.status) {
        setStatus(event.status)
        if (TERMINAL.includes(event.status)) source.close()
      }
    }
    source.addEventListener('log', onEvent)
    source.addEventListener('status', onEvent)
    source.onerror = () => source.close()
    return () => source.close()
  }, [id])

  const detail = useQuery({ queryKey: ['step-run', id, done], queryFn: () => api.stepRun(id), enabled: done })

  return (
    <div className="space-y-3">
      <div className="flex items-center gap-2">
        <RunStatusBadge status={status} />
        {detail.data?.durationMillis != null && <span className="text-xs text-muted">{(detail.data.durationMillis / 1000).toFixed(1)}s</span>}
        {detail.data?.exitCode != null && <span className="text-xs text-muted">exit {detail.data.exitCode}</span>}
        <code className="ml-auto truncate text-[10px] text-muted">{id}</code>
        {!done && <Button size="sm" variant="danger" icon={<Square className="size-3" />} onClick={() => api.cancelStepRun(id)}>Cancel</Button>}
      </div>
      <LogConsole events={events} height="50vh" />
      {detail.data?.message && <p className="text-xs text-muted">{detail.data.message}</p>}
    </div>
  )
}
