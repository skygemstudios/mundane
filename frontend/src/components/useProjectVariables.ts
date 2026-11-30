import { useQueries } from '@tanstack/react-query'
import { api } from '../api/client'
import type { PipelineSummary } from '../api/types'
import type { VariableField } from './VariableFields'

/**
 * The combined variables of several pipelines (each variable once), as the backend derives them for a project:
 * the first declared default / description wins, "used by" lists "pipeline › step".
 */
export function useProjectVariables(pipelineIds: string[], pipelines: PipelineSummary[] | undefined) {
  const results = useQueries({
    queries: pipelineIds.map((id) => ({ queryKey: ['pipeline-variables', id], queryFn: () => api.pipelineVariables(id) })),
  })
  const loading = results.some((r) => r.isLoading)
  const merged = new Map<string, VariableField>()
  results.forEach((r, i) => {
    const pipelineName = pipelines?.find((p) => p.id === pipelineIds[i])?.name ?? pipelineIds[i]
    r.data?.forEach((v) => {
      const existing = merged.get(v.name)
      const usedBy = v.usedBy.map((step) => `${pipelineName} › ${step}`)
      if (!existing) merged.set(v.name, { name: v.name, description: v.description, defaultValue: v.defaultValue, usedBy })
      else merged.set(v.name, {
        ...existing,
        description: existing.description ?? v.description,
        defaultValue: existing.defaultValue ?? v.defaultValue,
        usedBy: [...existing.usedBy, ...usedBy],
      })
    })
  })
  return { variables: [...merged.values()], loading }
}
