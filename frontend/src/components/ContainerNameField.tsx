import { useQuery } from '@tanstack/react-query'
import { Container } from 'lucide-react'
import { api } from '../api/client'
import { cx } from './ui'

export function isContainerVar(name: string) {
  return /^[a-z][A-Za-z0-9]*Container$/.test(name)
}

/** Live state of the container with this name: running, stopped or not created yet. */
export function ContainerStatusLine({ name }: { name: string }) {
  const status = useQuery({ queryKey: ['docker-status'], queryFn: api.dockerStatus, staleTime: 10000 })
  const containers = useQuery({ queryKey: ['containers'], queryFn: api.containers, enabled: !!status.data?.available && !!name, refetchInterval: 5000 })
  if (!name || !containers.data) return null
  const c = containers.data.find((x) => x.name === name)
  const [tone, text] = !c ? ['text-muted', 'Not created yet - the pipeline creates it']
    : c.state === 'running' ? ['text-success', `Running · ${c.status}`]
      : c.state === 'restarting' ? ['text-warning', `Restarting · ${c.status}`]
        : ['text-muted', `Stopped · ${c.status}`]
  return (
    <div className={cx('mt-1 flex items-center gap-1 text-xs', tone)}>
      <Container className="size-3.5" />{text}
    </div>
  )
}
