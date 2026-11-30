import { ExternalLink, Play, Square } from 'lucide-react'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { RunStatus } from '../api/types'
import { RunView, TERMINAL_RUN } from './RunView'
import { Button, ErrorBox, Modal, Spinner } from './ui'

/** Runs a project right away (its variables are already stored) and follows the run live. */
export function ProjectRunModal({ projectId, projectName, pipelineId, pipelineName, onClose }: {
  projectId: string; projectName: string; pipelineId: string; pipelineName: string; onClose: () => void
}) {
  const [runId, setRunId] = useState<string>()
  const [status, setStatus] = useState<RunStatus>()
  const [error, setError] = useState<unknown>()
  const started = useRef(false)
  const onFinished = useCallback((s: RunStatus) => setStatus(s), [])

  const start = useCallback(async () => {
    setError(undefined)
    setStatus(undefined)
    setRunId(undefined)
    try {
      setRunId((await api.runProject(projectId, pipelineId)).id)
    } catch (e) {
      setError(e)
    }
  }, [projectId, pipelineId])

  useEffect(() => {
    if (!started.current) {
      started.current = true
      start()
    }
  }, [start])

  const running = !!runId && !(status && TERMINAL_RUN.includes(status))
  return (
    <Modal open size="xl" onClose={onClose}
      title={<span className="flex items-center gap-2"><Play className="size-4 text-accent" />{projectName} <span className="font-normal text-muted">· {pipelineName}</span></span>}
      footer={<>
        {runId && <Link to={`/runs/${runId}`} className="mr-auto"><Button variant="ghost" icon={<ExternalLink className="size-4" />}>Open run</Button></Link>}
        {running && <Button variant="danger" icon={<Square className="size-3.5" />} onClick={() => api.cancelRun(runId!)}>Cancel</Button>}
        <Button variant="ghost" onClick={onClose}>Close</Button>
        {!running && (runId || error) ? <Button variant="primary" icon={<Play className="size-4" />} onClick={start}>Run again</Button> : null}
      </>}>
      <ErrorBox error={error} />
      {!runId && !error && <Spinner label="Starting…" />}
      {runId && <RunView key={runId} runId={runId} onFinished={onFinished} logHeight="62vh" />}
    </Modal>
  )
}
