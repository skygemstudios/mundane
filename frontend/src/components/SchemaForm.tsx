import { Plus, Trash2 } from 'lucide-react'
import type { JsonSchema } from '../api/types'
import { orderedKeys } from '../lib/schema'
import { CodeEditor } from './CodeEditor'
import { Button, Field, Input, Select } from './ui'

/**
 * Generic form generated from an engine's JSON Schema + uiSchema.
 * No engine-specific code lives here: a new engine only has to describe its fields.
 */
export function SchemaForm({ schema, uiSchema, value, onChange, readOnly }: {
  schema: JsonSchema
  uiSchema: Record<string, unknown>
  value: Record<string, unknown>
  onChange: (v: Record<string, unknown>) => void
  readOnly?: boolean
}) {
  const set = (key: string, v: unknown) => {
    const next = { ...value }
    if (v === undefined) delete next[key]
    else next[key] = v
    onChange(next)
  }
  return (
    <div className="space-y-5">
      {orderedKeys(schema, uiSchema).map((key) => (
        <SchemaField
          key={key}
          name={key}
          schema={schema.properties![key]}
          ui={(uiSchema[key] as Record<string, unknown>) ?? {}}
          required={schema.required?.includes(key) ?? false}
          value={value[key]}
          formValue={value}
          onChange={(v) => set(key, v)}
          readOnly={readOnly}
        />
      ))}
    </div>
  )
}

function SchemaField({ name, schema, ui, required, value, formValue, onChange, readOnly }: {
  name: string
  schema: JsonSchema
  ui: Record<string, unknown>
  required: boolean
  value: unknown
  formValue: Record<string, unknown>
  onChange: (v: unknown) => void
  readOnly?: boolean
}) {
  const label = schema.title ?? name
  const hint = schema.description

  if (ui['ui:widget'] === 'code') {
    // the editor language can follow another field, e.g. the File engine's "format"
    const from = ui['ui:languageFrom'] as string | undefined
    const languages = (ui['ui:languages'] as Record<string, string> | undefined) ?? {}
    const language = from ? languages[String(formValue[from])] ?? 'plaintext' : (ui['ui:language'] as string) ?? 'plaintext'
    return (
      <Field label={label} hint={hint} required={required} group>
        <CodeEditor value={(value as string) ?? ''} onChange={onChange} language={language} readOnly={readOnly} height={280} />
      </Field>
    )
  }
  if (Array.isArray(schema.type)) {
    // number or placeholder, e.g. retries: "{{retries}}"
    return (
      <Field label={label} hint={hint ?? 'A number or a {{placeholder}}'} required={required}>
        <Input value={value === undefined || value === null ? '' : String(value)} disabled={readOnly} className="font-mono text-[13px]"
          onChange={(e) => onChange(e.target.value === '' ? undefined : /^-?\d+$/.test(e.target.value) ? Number(e.target.value) : e.target.value)} />
      </Field>
    )
  }
  if (schema.enum) {
    return (
      <Field label={label} hint={hint} required={required}>
        <Select value={(value as string) ?? ''} onChange={(e) => onChange(e.target.value || undefined)} disabled={readOnly}>
          {!required && <option value="">—</option>}
          {schema.enum.map((o) => <option key={o} value={o}>{o}</option>)}
        </Select>
      </Field>
    )
  }
  switch (schema.type) {
    case 'integer':
    case 'number':
      return (
        <Field label={label} hint={hint} required={required}>
          <Input
            type="number"
            min={schema.minimum}
            value={value === undefined || value === null ? '' : String(value)}
            onChange={(e) => onChange(e.target.value === '' ? undefined : Number(e.target.value))}
            disabled={readOnly}
          />
        </Field>
      )
    case 'boolean':
      return (
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={Boolean(value)} onChange={(e) => onChange(e.target.checked)} disabled={readOnly} className="size-4 accent-[var(--accent)]" />
          {label}
        </label>
      )
    case 'array':
      return (
        <Field label={label} hint={hint ?? 'Comma separated'} required={required}>
          <Input
            value={Array.isArray(value) ? value.join(', ') : ''}
            onChange={(e) => {
              const parts = e.target.value.split(',').map((s) => s.trim()).filter(Boolean)
              const numeric = schema.items?.type === 'integer' || schema.items?.type === 'number'
              onChange(numeric ? parts.map(Number).filter((n) => !Number.isNaN(n)) : parts)
            }}
            disabled={readOnly}
            className="font-mono"
          />
        </Field>
      )
    case 'object':
      return (
        <Field label={label} hint={hint} required={required} group>
          <KeyValueEditor value={(value as Record<string, string>) ?? {}} onChange={onChange} readOnly={readOnly} />
        </Field>
      )
    default:
      return (
        <Field label={label} hint={hint} required={required}>
          <Input value={(value as string) ?? ''} onChange={(e) => onChange(e.target.value)} disabled={readOnly} className="font-mono text-[13px]" />
        </Field>
      )
  }
}

function KeyValueEditor({ value, onChange, readOnly }: { value: Record<string, string>; onChange: (v: Record<string, string>) => void; readOnly?: boolean }) {
  const rows = Object.entries(value)
  const update = (next: [string, string][]) => onChange(Object.fromEntries(next))
  return (
    <div className="space-y-2">
      {rows.map(([k, v], i) => (
        <div key={i} className="flex gap-2">
          <Input placeholder="KEY" value={k} disabled={readOnly} className="font-mono text-[13px]"
            onChange={(e) => update(rows.map((r, j) => (j === i ? [e.target.value, r[1]] : r)))} />
          <Input placeholder="value" value={v} disabled={readOnly} className="font-mono text-[13px]"
            onChange={(e) => update(rows.map((r, j) => (j === i ? [r[0], e.target.value] : r)))} />
          {!readOnly && <Button variant="ghost" icon={<Trash2 className="size-4" />} onClick={() => update(rows.filter((_, j) => j !== i))} />}
        </div>
      ))}
      {!readOnly && (
        <Button size="sm" variant="ghost" icon={<Plus className="size-3.5" />} onClick={() => update([...rows, [`VAR_${rows.length + 1}`, '']])}>
          Add variable
        </Button>
      )}
    </div>
  )
}
