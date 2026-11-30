import type { InputDefinition } from '../api/types'
import { FolderInput } from './FolderPicker'
import { Field, Input, Select } from './ui'

export interface SampleProps {
  inputs: InputDefinition[]
  sample: Record<string, unknown>
  setSample: (v: Record<string, unknown>) => void
  projectDir: string
  setProjectDir: (v: string) => void
  beforeRun: () => Promise<void>
}

export function SampleValues({ inputs, sample, setSample, projectDir, setProjectDir }: Omit<SampleProps, 'beforeRun'>) {
  return (
    <div className="space-y-3 rounded-lg border border-line bg-surface-2/40 p-3">
      <Field label={<code className="font-mono">vars.projectDir</code>} hint="Project folder the step runs in" group>
        <FolderInput value={projectDir} onChange={setProjectDir} />
      </Field>
      {inputs.map((input) => (
        <Field key={input.name} label={<code className="font-mono">{input.name}</code>} hint={input.description ?? undefined} required={input.required}>
          {input.type === 'BOOLEAN' ? (
            <Select value={String(sample[input.name] ?? '')} onChange={(e) => setSample({ ...sample, [input.name]: e.target.value === 'true' })}>
              <option value="true">true</option><option value="false">false</option>
            </Select>
          ) : input.type === 'ENUM' ? (
            <Select value={String(sample[input.name] ?? '')} onChange={(e) => setSample({ ...sample, [input.name]: e.target.value })}>
              {(input.options ?? []).map((o) => <option key={o}>{o}</option>)}
            </Select>
          ) : (
            <Input value={String(sample[input.name] ?? '')} onChange={(e) => setSample({ ...sample, [input.name]: e.target.value })} />
          )}
        </Field>
      ))}
    </div>
  )
}

