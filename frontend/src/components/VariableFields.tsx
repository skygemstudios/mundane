import { Check, Pencil, Sparkles } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { FolderInput } from './FolderPicker'
import { InfoTip } from './InfoTip'
import { ContainerStatusLine, isContainerVar } from './ContainerNameField'
import { JavaDetectedLine, JavaVersionField, isJavaVersionVar } from './JavaVersionField'
import { PortField, PortStatusLine, isPortVar } from './PortField'
import { Button, Input, cx } from './ui'
import type { ViewMode } from './ViewToggle'

export interface VariableField {
  name: string
  description: string | null
  defaultValue: string | null
  usedBy: string[]
  /** where Mundane detected defaultValue from, when it did */
  detectedFrom?: string | null
}

/** Absolute folder variables get a folder picker. */
export function isFolderVar(v: { name: string; defaultValue: string | null }) {
  return v.name === 'projectDir' || (/dir$/i.test(v.name) && !v.defaultValue)
}

/** "projectDir" -> "Project folder", "appName" -> "App name". */
export function humanize(name: string) {
  const words = name.replace(/([a-z0-9])([A-Z])/g, '$1 $2').replace(/[_-]+/g, ' ').toLowerCase().split(' ')
  const mapped = words.map((w) => (w === 'dir' ? 'folder' : w))
  const text = mapped.join(' ')
  return text.charAt(0).toUpperCase() + text.slice(1)
}

/**
 * Compact rows: label | input | info. Details (placeholder, which steps use it) live in the info pop-over;
 * a missing value is shown with an amber marker instead of extra text.
 */
export function VariableFields({ variables, values, onChange, pipelineId, errors, view = 'list', projectId }: {
  variables: VariableField[]
  values: Record<string, string>
  onChange: (values: Record<string, string>) => void
  pipelineId?: string
  errors?: Record<string, string | undefined>
  view?: ViewMode
  /** project being edited - its own port values do not count as taken */
  projectId?: string
}) {
  if (variables.length === 0) {
    return (
      <p className="rounded-lg border border-dashed border-line px-3 py-4 text-sm text-muted">
        The pipelines' templates use no variables{pipelineId && <> - add steps in <Link to={`/pipelines/${pipelineId}`} className="text-accent">the pipeline</Link></>}.
      </p>
    )
  }
  const missingCount = variables.filter((v) => !values[v.name] && !v.defaultValue).length
  if (view === 'boxes') {
    return (
      <div>
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {variables.map((v) => <VariableBox key={v.name} variable={v} value={values[v.name] ?? ''} error={errors?.[v.name]} projectId={projectId}
            onChange={(x) => onChange({ ...values, [v.name]: x })} />)}
        </div>
        <Summary missing={missingCount} />
      </div>
    )
  }
  return (
    <div>
      <div className="divide-y divide-line rounded-lg border border-line">
        {variables.map((v) => {
          const value = values[v.name] ?? ''
          const missing = !value && !v.defaultValue
          return (
            <div key={v.name} className={cx('grid grid-cols-1 items-center gap-x-4 gap-y-1.5 px-3 py-2.5 first:rounded-t-lg last:rounded-b-lg sm:grid-cols-[200px_minmax(0,1fr)_auto]', missing && 'bg-warning-soft/40')}>
              <label htmlFor={`var-${v.name}`} className="flex min-w-0 items-center gap-2">
                <span className={cx('size-1.5 shrink-0 rounded-full', missing ? 'bg-warning' : 'bg-success')} />
                <span className="min-w-0">
                  <span className="block truncate text-sm font-medium">{v.description ?? humanize(v.name)}</span>
                  <span className="block truncate font-mono text-[11px] text-muted">{v.name}</span>
                </span>
              </label>
              <div className="min-w-0">
                {isJavaVersionVar(v.name)
                  ? <JavaVersionField value={value} detected={v.defaultValue} detectedFrom={v.detectedFrom ?? null} onChange={(x) => onChange({ ...values, [v.name]: x })} />
                  : isFolderVar(v)
                  ? <FolderInput value={value} onChange={(x) => onChange({ ...values, [v.name]: x })} placeholder={v.defaultValue ?? 'Choose a folder'} />
                  : isPortVar(v.name)
                    ? <PortField name={v.name} value={value} projectId={projectId} onChange={(x) => onChange({ ...values, [v.name]: x })} />
                    : <Input id={`var-${v.name}`} value={value} placeholder={v.defaultValue ?? 'Enter a value'}
                        onChange={(e) => onChange({ ...values, [v.name]: e.target.value })} />}
                {!isJavaVersionVar(v.name) && !value && v.detectedFrom && <div className="mt-1 text-xs text-muted">Auto: <span className="font-mono">{v.defaultValue}</span> - {v.detectedFrom}</div>}
                {isContainerVar(v.name) && <ContainerStatusLine name={value || v.defaultValue || ''} />}
                {errors?.[v.name] && <div className="mt-1 text-xs text-danger">{errors[v.name]}</div>}
              </div>
              <InfoTip className="justify-self-end">
                <div className="mb-1 font-semibold">{humanize(v.name)}</div>
                <div className="mb-2 text-muted">Templates use it as <code className="font-mono text-fg">{`{{vars.${v.name}}}`}</code></div>
                <div className="text-muted">Used by</div>
                <ul className="mt-0.5 list-disc space-y-0.5 pl-4">{v.usedBy.map((u) => <li key={u}>{u}</li>)}</ul>
                {v.defaultValue && <div className="mt-2 text-muted">Default: <code className="font-mono text-fg">{v.defaultValue}</code></div>}
              </InfoTip>
            </div>
          )
        })}
      </div>
      <Summary missing={missingCount} />
    </div>
  )
}

function Summary({ missing }: { missing: number }) {
  return (
    <div className="mt-2 text-xs text-muted">
      {missing === 0 ? 'All values are set.' : <><span className="mr-1 inline-block size-1.5 rounded-full bg-warning align-middle" />{missing} value{missing === 1 ? '' : 's'} still needed.</>}
    </div>
  )
}

/** Box view of one variable: the value is the main content; the pencil edits it in place. */
function VariableBox({ variable: v, value, onChange, error, projectId }: { variable: VariableField; value: string; onChange: (v: string) => void; error?: string; projectId?: string }) {
  const missing = !value && !v.defaultValue
  const [editing, setEditing] = useState(false)
  return (
    <div className={cx('flex flex-col rounded-xl border p-3.5 transition', missing ? 'border-warning/50 bg-warning-soft/30' : 'border-line bg-surface')}>
      <div className="flex items-start gap-2">
        <span className={cx('mt-1.5 size-2 shrink-0 rounded-full', missing ? 'bg-warning' : 'bg-success')} />
        <div className="min-w-0 flex-1">
          <div className="truncate text-sm font-semibold">{v.description ?? humanize(v.name)}</div>
          <div className="truncate font-mono text-[11px] text-muted">{`{{vars.${v.name}}}`}</div>
        </div>
        {!editing && <Button size="sm" variant="ghost" icon={<Pencil className="size-3.5" />} title="Edit value" onClick={() => setEditing(true)} />}
        <InfoTip>
          <div className="mb-1 font-semibold">{humanize(v.name)}</div>
          <div className="text-muted">Used by</div>
          <ul className="mt-0.5 list-disc space-y-0.5 pl-4">{v.usedBy.map((u) => <li key={u}>{u}</li>)}</ul>
        </InfoTip>
      </div>

      <div className="mt-3 min-h-9">
        {editing ? (
          <div className="flex gap-1.5">
            <div className="min-w-0 flex-1">
              {isJavaVersionVar(v.name)
                ? <JavaVersionField value={value} detected={v.defaultValue} detectedFrom={v.detectedFrom ?? null} onChange={onChange} />
                : isFolderVar(v)
                ? <FolderInput value={value} onChange={onChange} placeholder={v.defaultValue ?? 'Choose a folder'} />
                : isPortVar(v.name)
                  ? <PortField name={v.name} value={value} projectId={projectId} autoFocus onChange={onChange}
                      onKeyDown={(e) => { if (e.key === 'Enter' || e.key === 'Escape') setEditing(false) }} />
                  : <Input autoFocus value={value} placeholder={v.defaultValue ?? 'Enter a value'} onChange={(e) => onChange(e.target.value)}
                      onKeyDown={(e) => { if (e.key === 'Enter' || e.key === 'Escape') setEditing(false) }} />}
            </div>
            <Button icon={<Check className="size-4" />} title="Done" onClick={() => setEditing(false)} />
          </div>
        ) : value ? (
          <>
            <button onClick={() => setEditing(true)} title="Click to edit"
              className="w-full cursor-text rounded-lg bg-surface-2 px-2.5 py-2 text-left font-mono text-[13px] break-all hover:ring-1 hover:ring-accent/40">
              {value}
            </button>
            {isPortVar(v.name) && <PortStatusLine value={value} projectId={projectId} />}
            {isJavaVersionVar(v.name) && <JavaDetectedLine value={value} detected={v.defaultValue} detectedFrom={v.detectedFrom ?? null} />}
            {isContainerVar(v.name) && <ContainerStatusLine name={value} />}
          </>
        ) : v.detectedFrom ? (
          <>
            <button onClick={() => setEditing(true)} title="Detected automatically - click to choose another value"
              className="flex w-full cursor-pointer items-center gap-2 rounded-lg bg-surface-2 px-2.5 py-2 text-left font-mono text-[13px] hover:ring-1 hover:ring-accent/40">
              {v.defaultValue}
              <span className="ml-auto flex items-center gap-1 rounded bg-accent-soft px-1.5 py-0.5 font-sans text-[10px] text-accent"><Sparkles className="size-3" />auto</span>
            </button>
            <div className="mt-1 text-xs text-muted">{v.detectedFrom}</div>
            {isContainerVar(v.name) && <ContainerStatusLine name={v.defaultValue ?? ''} />}
          </>
        ) : (
          <button onClick={() => setEditing(true)}
            className="w-full cursor-pointer rounded-lg border border-dashed border-warning/60 px-2.5 py-2 text-left text-sm text-warning hover:bg-warning-soft">
            {v.defaultValue ? <>Default: <span className="font-mono">{v.defaultValue}</span></> : 'Not set - click to add a value'}
          </button>
        )}
        {error && <div className="mt-1 text-xs text-danger">{error}</div>}
      </div>

    </div>
  )
}
