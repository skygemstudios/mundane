import Editor from '@monaco-editor/react'
import { useColorScheme } from '../lib/useColorScheme'

export function CodeEditor({ value, onChange, language = 'shell', height = 220, readOnly }: {
  value: string
  onChange?: (v: string) => void
  language?: string
  height?: number | string
  readOnly?: boolean
}) {
  const scheme = useColorScheme()
  return (
    <div className="overflow-hidden rounded-lg border border-line">
      <Editor
        height={height}
        language={language}
        value={value}
        theme={scheme === 'dark' ? 'vs-dark' : 'light'}
        onChange={(v) => onChange?.(v ?? '')}
        options={{
          readOnly,
          minimap: { enabled: false },
          fontFamily: 'JetBrains Mono, monospace',
          fontSize: 13,
          lineNumbersMinChars: 3,
          scrollBeyondLastLine: false,
          padding: { top: 10, bottom: 10 },
          renderLineHighlight: readOnly ? 'none' : 'line',
          overviewRulerLanes: 0,
          scrollbar: { verticalScrollbarSize: 8, horizontalScrollbarSize: 8 },
          tabSize: 2,
          automaticLayout: true,
        }}
      />
    </div>
  )
}
