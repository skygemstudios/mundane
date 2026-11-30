import { Container, FileText, HeartPulse, Layers, Package, Terminal } from 'lucide-react'
import type { ReactNode } from 'react'

export function engineIcon(id: string, className = 'size-5'): ReactNode {
  switch (id) {
    case 'file@1': return <FileText className={className} />
    case 'docker-build@1': return <Package className={className} />
    case 'docker-run@1': return <Container className={className} />
    case 'compose@1': return <Layers className={className} />
    case 'check@1': return <HeartPulse className={className} />
    default: return <Terminal className={className} />
  }
}
