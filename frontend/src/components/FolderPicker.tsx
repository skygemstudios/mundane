import { useQuery } from '@tanstack/react-query'
import { ArrowUp, FileText, Folder, FolderOpen } from 'lucide-react'
import { useState } from 'react'
import { api } from '../api/client'
import { Button, ErrorBox, Input, Modal, Spinner } from './ui'

export function FolderInput({ value, onChange, placeholder }: { value: string; onChange: (v: string) => void; placeholder?: string }) {
  const [open, setOpen] = useState(false)
  return (
    <div className="flex gap-2">
      <Input value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder ?? '/path/to/project'} className="font-mono text-[13px]" />
      <Button icon={<FolderOpen className="size-4" />} onClick={() => setOpen(true)}>Browse</Button>
      {open && <FolderPickerModal initial={value} onClose={() => setOpen(false)} onPick={(p) => { onChange(p); setOpen(false) }} />}
    </div>
  )
}

function FolderPickerModal({ initial, onClose, onPick }: { initial: string; onClose: () => void; onPick: (p: string) => void }) {
  const [path, setPath] = useState<string | undefined>(initial || undefined)
  const { data, isLoading, error } = useQuery({ queryKey: ['browse', path], queryFn: () => api.browse(path) })
  const inspect = useQuery({ queryKey: ['inspect', data?.path], queryFn: () => api.inspect(data!.path), enabled: !!data })

  return (
    <Modal open onClose={onClose} wide title="Choose a project folder"
      footer={<>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
        <Button variant="primary" disabled={!data} onClick={() => data && onPick(data.path)}>Use this folder</Button>
      </>}>
      <div className="mb-3 flex items-center gap-2">
        <Button size="sm" icon={<ArrowUp className="size-3.5" />} disabled={!data?.parent} onClick={() => setPath(data?.parent ?? undefined)}>Up</Button>
        <code className="min-w-0 truncate text-xs text-muted">{data?.path}</code>
      </div>
      {inspect.data && inspect.data.markers.length > 0 && (
        <div className="mb-3 flex flex-wrap items-center gap-1.5 rounded-lg bg-accent-soft px-3 py-2 text-xs text-accent">
          Detected: {inspect.data.markers.map((m) => <code key={m} className="rounded bg-surface px-1.5 py-0.5 font-mono">{m}</code>)}
        </div>
      )}
      <ErrorBox error={error} />
      {isLoading ? <Spinner /> : (
        <ul className="divide-y divide-line rounded-lg border border-line">
          {data?.entries.map((entry) => (
            <li key={entry.path}>
              <button disabled={!entry.directory} onClick={() => setPath(entry.path)}
                className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm hover:bg-surface-2 disabled:cursor-default disabled:text-muted disabled:hover:bg-transparent cursor-pointer">
                {entry.directory ? <Folder className="size-4 text-accent" /> : <FileText className="size-4" />}
                {entry.name}
              </button>
            </li>
          ))}
          {data?.entries.length === 0 && <li className="px-3 py-4 text-center text-sm text-muted">Empty folder</li>}
        </ul>
      )}
    </Modal>
  )
}
