import { ArrowDown, ArrowUp, Plus, Trash2, Workflow } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { PipelineSummary } from '../api/types'
import { Button, Select } from './ui'

/** Ordered list of pipelines with add / remove / reorder. */
export function PipelinePicker({ value, onChange, pipelines, renderActions }: {
  value: string[]
  onChange: (ids: string[]) => void
  pipelines: PipelineSummary[]
  renderActions?: (id: string) => React.ReactNode
}) {
  const available = pipelines.filter((p) => !value.includes(p.id))
  const move = (i: number, j: number) => {
    const next = [...value]
    ;[next[i], next[j]] = [next[j], next[i]]
    onChange(next)
  }
  return (
    <div className="space-y-2">
      {value.length === 0 && <p className="rounded-lg border border-dashed border-line px-3 py-3 text-sm text-muted">No pipelines yet - add at least one.</p>}
      <ul className="space-y-2">
        {value.map((id, i) => {
          const p = pipelines.find((x) => x.id === id)
          return (
            <li key={id} className="flex items-center gap-2 rounded-lg border border-line px-3 py-2">
              <Workflow className="size-4 shrink-0 text-accent" />
              <div className="min-w-0 flex-1">
                {p ? <Link to={`/pipelines/${id}`} className="block truncate text-sm font-medium hover:text-accent">{p.name}</Link>
                  : <span className="text-sm text-danger">{id} (deleted)</span>}
                {p && <div className="truncate text-[11px] text-muted">{p.stepTemplates.length ? p.stepTemplates.join(' › ') : 'no steps yet'}</div>}
              </div>
              {renderActions?.(id)}
              <Button size="sm" variant="ghost" icon={<ArrowUp className="size-3.5" />} disabled={i === 0} onClick={() => move(i, i - 1)} />
              <Button size="sm" variant="ghost" icon={<ArrowDown className="size-3.5" />} disabled={i === value.length - 1} onClick={() => move(i, i + 1)} />
              <Button size="sm" variant="ghost" icon={<Trash2 className="size-3.5" />} onClick={() => onChange(value.filter((x) => x !== id))} />
            </li>
          )
        })}
      </ul>
      {available.length === 0 && pipelines.length > 0 && (
        <p className="text-xs text-muted">All pipelines are added. <Link to="/pipelines" className="text-accent">Create another pipeline</Link> to add more.</p>
      )}
      {available.length > 0 && (
        <div className="flex items-center gap-2">
          <Plus className="size-4 text-muted" />
          <Select value="" onChange={(e) => e.target.value && onChange([...value, e.target.value])} className="w-72">
            <option value="">Add a pipeline…</option>
            {available.map((p) => <option key={p.id} value={p.id}>{p.name}{p.stepTemplates.length === 0 ? ' (no steps yet)' : ''}</option>)}
          </Select>
        </div>
      )}
    </div>
  )
}
