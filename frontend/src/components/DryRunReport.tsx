import type { DryRunResponse } from '../api/types'
import { ValidationList } from './ValidationList'
import { Badge, cx } from './ui'

/** Result of a dry run: per step, what would run and the pre-run checks. */
export function DryRunReport({ result }: { result: DryRunResponse }) {
  const pipelineIssues = { ...result.pipeline, issues: result.pipeline.issues.filter((i) => i.severity !== 'INFO') }
  return (
    <div className="space-y-3">
      <div className={cx('rounded-lg px-3 py-2 text-sm font-medium', result.valid ? 'bg-success-soft text-success' : 'bg-danger-soft text-danger')}>
        {result.valid ? 'Every step can run - nothing was executed' : 'Some steps would fail before running'}
      </div>
      {pipelineIssues.issues.length > 0 && <ValidationList report={pipelineIssues} />}
      {result.steps.map((s) => (
        <details key={s.index} className="rounded-lg border border-line" open={!s.validation.valid}>
          <summary className="flex cursor-pointer items-center gap-2 px-3 py-2 text-sm">
            <Badge tone={s.validation.valid ? 'success' : 'danger'}>{s.validation.valid ? 'ok' : 'error'}</Badge>
            <span className="font-medium">{s.index + 1}. {s.name}</span>
            <span className="text-xs text-muted">{s.template}@{s.version}</span>
          </summary>
          <div className="space-y-2 border-t border-line p-3">
            <pre className="max-h-64 overflow-auto rounded-lg bg-console p-3 font-mono text-[12px] text-console-fg">{JSON.stringify(s.rendered, null, 2)}</pre>
            {s.validation.issues.length > 0 && <ValidationList report={s.validation} />}
          </div>
        </details>
      ))}
    </div>
  )
}
