import { CheckCircle2, CircleDashed, Loader2, Timer, XCircle, Ban } from 'lucide-react'
import type { RunStatus, StepRunStatus, TemplateStatus } from '../api/types'
import { Badge } from './ui'

export function TemplateStatusBadge({ status }: { status: TemplateStatus }) {
  const tone = status === 'PUBLISHED' ? 'success' : status === 'DRAFT' ? 'warning' : 'neutral'
  return <Badge tone={tone}>{status.toLowerCase()}</Badge>
}

export function RunStatusBadge({ status }: { status: StepRunStatus | RunStatus }) {
  switch (status) {
    case 'SUCCEEDED': return <Badge tone="success"><CheckCircle2 className="size-3" />succeeded</Badge>
    case 'FAILED': return <Badge tone="danger"><XCircle className="size-3" />failed</Badge>
    case 'TIMED_OUT': return <Badge tone="danger"><Timer className="size-3" />timed out</Badge>
    case 'CANCELLED': return <Badge tone="neutral"><Ban className="size-3" />cancelled</Badge>
    case 'SKIPPED': return <Badge tone="neutral"><Ban className="size-3" />skipped</Badge>
    case 'RUNNING': return <Badge tone="info"><Loader2 className="size-3 animate-spin" />running</Badge>
    default: return <Badge><CircleDashed className="size-3" />pending</Badge>
  }
}
