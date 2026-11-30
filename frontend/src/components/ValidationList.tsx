import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react'
import type { ValidationReport } from '../api/types'
import { cx } from './ui'

const icons = {
  ERROR: <XCircle className="size-4 text-danger" />,
  WARNING: <AlertTriangle className="size-4 text-warning" />,
  INFO: <Info className="size-4 text-info" />,
}

export function ValidationList({ report }: { report: ValidationReport | undefined }) {
  if (!report) return <p className="text-sm text-muted">Not validated yet.</p>
  const errors = report.issues.filter((i) => i.severity === 'ERROR').length
  const warnings = report.issues.filter((i) => i.severity === 'WARNING').length
  return (
    <div className="space-y-3">
      <div className={cx('flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium',
        report.valid ? 'bg-success-soft text-success' : 'bg-danger-soft text-danger')}>
        {report.valid ? <CheckCircle2 className="size-4" /> : <XCircle className="size-4" />}
        {report.valid ? 'Ready to publish' : `${errors} error${errors === 1 ? '' : 's'} must be fixed`}
        {warnings > 0 && <span className="ml-auto text-xs font-normal text-warning">{warnings} warning{warnings === 1 ? '' : 's'}</span>}
      </div>
      <ul className="space-y-2">
        {report.issues.map((issue, i) => (
          <li key={i} className="flex gap-2.5 rounded-lg border border-line px-3 py-2.5">
            <div className="mt-0.5 shrink-0">{icons[issue.severity]}</div>
            <div className="min-w-0 text-sm">
              <div>{issue.message}</div>
              {(issue.field || issue.line) && (
                <div className="mt-0.5 font-mono text-[11px] text-muted">
                  {issue.field}{issue.line ? ` · line ${issue.line}` : ''}
                </div>
              )}
              {issue.hint && <div className="mt-1 text-xs text-muted">{issue.hint}</div>}
            </div>
          </li>
        ))}
      </ul>
    </div>
  )
}
