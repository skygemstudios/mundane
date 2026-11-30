import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, Loader2, XCircle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import { Input, cx } from './ui'

/** Variables named like "port", "backendPort", "frontendPort". */
/** Ports on this machine (free / taken checks apply). containerPort is the app's port inside its container, not one of them. */
export function isPortVar(name: string) {
  return /port$/i.test(name) && name !== 'containerPort'
}

/** A sensible starting point for suggestions. */
function preferredPort(name: string) {
  return /front|web|ui|client/i.test(name) ? 3000 : 8080
}

function useDebounced<T>(value: T, ms = 400) {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const t = setTimeout(() => setDebounced(value), ms)
    return () => clearTimeout(t)
  }, [value, ms])
  return debounced
}

/** Shows whether a port is free (and who holds it otherwise). */
export function PortStatusLine({ value, projectId }: { value: string; projectId?: string }) {
  const port = useDebounced(value.trim())
  const valid = /^\d{1,5}$/.test(port) && Number(port) >= 1 && Number(port) <= 65535
  const status = useQuery({ queryKey: ['port', port, projectId], queryFn: () => api.checkPort(Number(port), projectId), enabled: valid, staleTime: 5000 })
  if (!port) return null
  if (!valid) return <div className="mt-1 flex items-center gap-1 text-xs text-danger"><XCircle className="size-3.5" />Not a valid port (1–65535)</div>
  if (status.isLoading) return <div className="mt-1 flex items-center gap-1 text-xs text-muted"><Loader2 className="size-3.5 animate-spin" />Checking…</div>
  if (!status.data) return null
  return status.data.available
    ? <div className="mt-1 flex items-center gap-1 text-xs text-success"><CheckCircle2 className="size-3.5" />{status.data.kind === 'SELF' ? `Free - ${status.data.usedBy}` : 'Free'}</div>
    : <div className="mt-1 flex items-center gap-1 text-xs text-warning"><XCircle className="size-3.5" />In use by {status.data.usedBy}</div>
}

/** Port input with live free / in-use status and clickable free-port suggestions. */
export function PortField({ name, value, onChange, projectId, autoFocus, onKeyDown }: {
  name: string
  value: string
  onChange: (v: string) => void
  projectId?: string
  autoFocus?: boolean
  onKeyDown?: (e: React.KeyboardEvent<HTMLInputElement>) => void
}) {
  const near = /^\d+$/.test(value) ? Number(value) : preferredPort(name)
  const suggestions = useQuery({ queryKey: ['port-suggestions', near, projectId], queryFn: () => api.suggestPorts(near, projectId), staleTime: 10000 })
  return (
    <div>
      <Input id={`var-${name}`} autoFocus={autoFocus} inputMode="numeric" value={value} placeholder={`e.g. ${preferredPort(name)}`}
        onChange={(e) => onChange(e.target.value)} onKeyDown={onKeyDown} className="font-mono" />
      <PortStatusLine value={value} projectId={projectId} />
      {suggestions.data && suggestions.data.length > 0 && (
        <div className="mt-1.5 flex flex-wrap items-center gap-1">
          <span className="text-[11px] text-muted">Free:</span>
          {suggestions.data.map((s) => (
            <button key={s.port} type="button" onClick={() => onChange(String(s.port))}
              className={cx('cursor-pointer rounded-md border px-1.5 py-0.5 font-mono text-[11px] transition',
                String(s.port) === value ? 'border-success bg-success-soft text-success' : 'border-line hover:border-accent hover:text-accent')}>
              {s.port}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
