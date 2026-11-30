import { Sparkles } from 'lucide-react'
import { cx } from './ui'

export const JAVA_RUNTIMES = ['17', '21', '25']

export function isJavaVersionVar(name: string) {
  return name === 'javaVersion'
}

/**
 * Auto / 17 / 21 / 25. "Auto" (empty value) uses the version Mundane detects from pom.xml, Gradle or the built jar.
 */
export function JavaVersionField({ value, onChange, detected, detectedFrom }: {
  value: string
  onChange: (v: string) => void
  detected: string | null
  detectedFrom: string | null
}) {
  const options = [{ id: '', label: detected ? `Auto (${detected})` : 'Auto' }, ...JAVA_RUNTIMES.map((v) => ({ id: v, label: v }))]
  return (
    <div>
      <div className="inline-flex flex-wrap rounded-lg border border-line p-0.5" role="radiogroup" aria-label="Java version">
        {options.map((o) => (
          <button key={o.id || 'auto'} type="button" role="radio" aria-checked={value === o.id} onClick={() => onChange(o.id)}
            className={cx('flex cursor-pointer items-center gap-1 rounded-md px-2.5 py-1 text-sm transition',
              value === o.id ? 'bg-accent-soft font-medium text-accent' : 'text-muted hover:text-fg')}>
            {o.id === '' && <Sparkles className="size-3.5" />}{o.label}
          </button>
        ))}
      </div>
      <JavaDetectedLine value={value} detected={detected} detectedFrom={detectedFrom} />
    </div>
  )
}

export function JavaDetectedLine({ value, detected, detectedFrom }: { value: string; detected: string | null; detectedFrom: string | null }) {
  if (!detected) {
    return value ? null : <div className="mt-1 text-xs text-warning">Nothing to detect from yet - choose a version or set the project folder</div>
  }
  if (!value) return <div className="mt-1 flex items-center gap-1 text-xs text-muted"><Sparkles className="size-3.5 text-accent" />{detectedFrom}</div>
  if (value !== detected) {
    return <div className="mt-1 text-xs text-warning">Overrides the detected Java {detected} ({detectedFrom})</div>
  }
  return null
}
