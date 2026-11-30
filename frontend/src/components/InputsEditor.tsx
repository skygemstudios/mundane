import { Plus, Trash2, Variable } from 'lucide-react'
import { INPUT_TYPES, type InputDefinition, type InputType } from '../api/types'
import { Button, Input, Select } from './ui'

export function InputsEditor({ inputs, onChange, readOnly }: { inputs: InputDefinition[]; onChange: (v: InputDefinition[]) => void; readOnly?: boolean }) {
  const update = (i: number, patch: Partial<InputDefinition>) => onChange(inputs.map((x, j) => (j === i ? { ...x, ...patch } : x)))

  return (
    <div className="space-y-3">
      {inputs.length === 0 && (
        <div className="rounded-lg border border-dashed border-line px-3 py-3 text-xs leading-relaxed text-muted">
          <Variable className="mr-1.5 inline size-4 align-text-bottom" />
          No inputs yet. Each input becomes a <code className="font-mono">{'{{name}}'}</code> placeholder.
        </div>
      )}
      {inputs.map((input, i) => (
        <div key={i} className="space-y-2 rounded-lg border border-line bg-surface-2/50 p-3">
          <div className="flex gap-2">
            <Input value={input.name} placeholder="name" disabled={readOnly} className="font-mono text-[13px]"
              onChange={(e) => update(i, { name: e.target.value })} />
            <Select value={input.type} disabled={readOnly} className="w-28 shrink-0"
              onChange={(e) => update(i, { type: e.target.value as InputType })}>
              {INPUT_TYPES.map((t) => <option key={t} value={t}>{t.toLowerCase()}</option>)}
            </Select>
            {!readOnly && <Button variant="ghost" icon={<Trash2 className="size-4" />} onClick={() => onChange(inputs.filter((_, j) => j !== i))} />}
          </div>
          <div className="flex gap-2">
            {input.type === 'BOOLEAN' ? (
              <Select value={String(input.defaultValue ?? '')} disabled={readOnly}
                onChange={(e) => update(i, { defaultValue: e.target.value === '' ? null : e.target.value === 'true' })}>
                <option value="">no default</option>
                <option value="true">true</option>
                <option value="false">false</option>
              </Select>
            ) : (
              <Input value={input.defaultValue == null ? '' : String(input.defaultValue)} placeholder="default value" disabled={readOnly}
                onChange={(e) => update(i, { defaultValue: e.target.value === '' ? null : input.type === 'NUMBER' || input.type === 'PORT' ? Number(e.target.value) : e.target.value })} />
            )}
            <label className="flex shrink-0 items-center gap-1.5 text-xs text-muted">
              <input type="checkbox" checked={input.required} disabled={readOnly} className="accent-[var(--accent)]"
                onChange={(e) => update(i, { required: e.target.checked })} />
              required
            </label>
          </div>
          {input.type === 'ENUM' && (
            <Input value={(input.options ?? []).join(', ')} placeholder="options, comma separated" disabled={readOnly}
              onChange={(e) => update(i, { options: e.target.value.split(',').map((s) => s.trim()).filter(Boolean) })} />
          )}
          <Input value={input.description ?? ''} placeholder="description (optional)" disabled={readOnly}
            onChange={(e) => update(i, { description: e.target.value })} />
        </div>
      ))}
      {!readOnly && (
        <Button size="sm" variant="secondary" icon={<Plus className="size-3.5" />}
          onClick={() => onChange([...inputs, { name: `input${inputs.length + 1}`, type: 'STRING', defaultValue: null, required: false }])}>
          Add input
        </Button>
      )}
    </div>
  )
}
