import { Check, Copy, Maximize2, Minimize2, WrapText } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { cx } from './ui'

/** Anything with a timestamp, a stream and a line (step-run and pipeline-run log events). */
export interface LogLine {
  type: string
  timestamp: string
  stream: string | null
  line: string | null
}

/**
 * Terminal-like log view. Follows new output while scrolled to the bottom, can wrap / unwrap long lines,
 * and can be expanded to the full window.
 */
export function LogConsole({ events, height = 320, title }: { events: LogLine[]; height?: number | string; title?: string }) {
  const ref = useRef<HTMLDivElement>(null)
  const [expanded, setExpanded] = useState(false)
  const [wrap, setWrap] = useState(true)
  const [follow, setFollow] = useState(true)
  const logs = events.filter((e) => e.type === 'LOG')
  const [copied, setCopied] = useState(false)

  const copy = async () => {
    const text = logs.map((e) => e.line ?? '').join('\n')
    try {
      await navigator.clipboard.writeText(text)
    } catch {
      // older browsers / non-secure contexts
      const area = document.createElement('textarea')
      area.value = text
      area.style.position = 'fixed'
      area.style.opacity = '0'
      document.body.appendChild(area)
      area.select()
      document.execCommand('copy')
      area.remove()
    }
    setCopied(true)
    setTimeout(() => setCopied(false), 1500)
  }

  useEffect(() => {
    if (follow) ref.current?.scrollTo({ top: ref.current.scrollHeight })
  }, [logs.length, follow, expanded])

  useEffect(() => {
    if (!expanded) return
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setExpanded(false) }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [expanded])

  const onScroll = () => {
    const el = ref.current
    if (el) setFollow(el.scrollHeight - el.scrollTop - el.clientHeight < 24)
  }

  const toolbar = (
    <div className="flex items-center gap-1 border-b border-white/10 px-3 py-1.5 text-[11px] text-console-fg/60">
      <span className="truncate">{title ?? 'Output'}</span>
      <span className="ml-1 opacity-60">· {logs.length} lines</span>
      {!follow && (
        <button onClick={() => setFollow(true)} className="ml-2 rounded bg-white/10 px-1.5 py-0.5 text-console-fg hover:bg-white/20 cursor-pointer">
          Jump to latest
        </button>
      )}
      <button onClick={copy} disabled={logs.length === 0} title="Copy this output"
        className={cx('ml-auto flex items-center gap-1 rounded px-1.5 py-1 hover:bg-white/10 cursor-pointer disabled:cursor-default disabled:opacity-40', copied && 'text-emerald-300')}>
        {copied ? <Check className="size-3.5" /> : <Copy className="size-3.5" />}
        {copied ? 'Copied' : 'Copy'}
      </button>
      <button onClick={() => setWrap(!wrap)} title={wrap ? 'Do not wrap long lines' : 'Wrap long lines'}
        className={cx('rounded p-1 hover:bg-white/10 cursor-pointer', wrap && 'text-console-fg')}>
        <WrapText className="size-3.5" />
      </button>
      <button onClick={() => setExpanded(!expanded)} title={expanded ? 'Exit full screen (Esc)' : 'Full screen'}
        className="flex items-center gap-1 rounded px-1.5 py-1 hover:bg-white/10 cursor-pointer">
        {expanded ? <Minimize2 className="size-3.5" /> : <Maximize2 className="size-3.5" />}
        {expanded ? 'Exit full screen' : 'Expand'}
      </button>
    </div>
  )

  const body = (
    <div ref={ref} onScroll={onScroll} className="min-h-0 flex-1 overflow-auto p-3 font-mono text-[13px] leading-relaxed">
      {logs.length === 0 && <div className="opacity-50">Waiting for output…</div>}
      {logs.map((e, i) => (
        <div key={i} className={cx('flex gap-3', wrap ? 'whitespace-pre-wrap break-all' : 'whitespace-pre')}>
          {e.timestamp && <span className="shrink-0 select-none opacity-35">{new Date(e.timestamp).toLocaleTimeString()}</span>}
          <span className={e.stream === 'stderr' ? 'text-amber-300' : e.stream === 'system' ? 'text-sky-300 opacity-80' : ''}>{e.line}</span>
        </div>
      ))}
    </div>
  )

  if (expanded) {
    return (
      <>
        <div style={{ height }} className="grid place-items-center rounded-lg bg-console text-xs text-console-fg/50">Shown full screen</div>
        <div className="fixed inset-0 z-[60] flex flex-col bg-console text-console-fg">
          {toolbar}
          {body}
        </div>
      </>
    )
  }
  return (
    <div style={{ height }} className="flex flex-col overflow-hidden rounded-lg bg-console text-console-fg">
      {toolbar}
      {body}
    </div>
  )
}
