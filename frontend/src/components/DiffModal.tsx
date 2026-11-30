import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api/client'
import type { TemplateVersionInfo } from '../api/types'
import { ErrorBox, Field, Modal, Select, Spinner, cx } from './ui'

/** Compare two published versions of a template (unified diff from the API). */
export function DiffModal({ name, versions, onClose }: { name: string; versions: TemplateVersionInfo[]; onClose: () => void }) {
  const sorted = [...versions].sort((a, b) => a.version - b.version)
  const [from, setFrom] = useState(sorted[sorted.length - 2]?.version ?? sorted[0].version)
  const [to, setTo] = useState(sorted[sorted.length - 1].version)
  const diff = useQuery({ queryKey: ['diff', name, from, to], queryFn: () => api.diff(name, from, to), enabled: from !== to })

  return (
    <Modal open wide onClose={onClose} title={`Compare versions of ${name}`}>
      <div className="mb-4 grid grid-cols-2 gap-3">
        <Field label="From">
          <Select value={from} onChange={(e) => setFrom(Number(e.target.value))}>
            {sorted.map((v) => <option key={v.version} value={v.version}>v{v.version}</option>)}
          </Select>
        </Field>
        <Field label="To">
          <Select value={to} onChange={(e) => setTo(Number(e.target.value))}>
            {sorted.map((v) => <option key={v.version} value={v.version}>v{v.version}</option>)}
          </Select>
        </Field>
      </div>
      {from === to && <p className="text-sm text-muted">Pick two different versions.</p>}
      <ErrorBox error={diff.error} />
      {diff.isLoading && <Spinner />}
      {diff.data && (
        diff.data.unifiedDiff.trim() === ''
          ? <p className="text-sm text-muted">These versions have identical content.</p>
          : (
            <pre className="max-h-[50vh] overflow-auto rounded-lg bg-console p-3 font-mono text-[12px] leading-relaxed text-console-fg">
              {diff.data.unifiedDiff.split('\n').map((line, i) => (
                <div key={i} className={cx(
                  line.startsWith('+') && !line.startsWith('+++') && 'bg-emerald-500/15 text-emerald-300',
                  line.startsWith('-') && !line.startsWith('---') && 'bg-rose-500/15 text-rose-300',
                  line.startsWith('@@') && 'text-sky-300',
                  (line.startsWith('+++') || line.startsWith('---')) && 'opacity-60',
                )}>{line || ' '}</div>
              ))}
            </pre>
          )
      )}
    </Modal>
  )
}
