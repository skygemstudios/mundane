import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { api } from '../api/client'
import type { VariableField } from './VariableFields'

/** Variables Mundane can work out by itself. */
export function isDetectable(name: string) {
  return name === 'javaVersion' || name === 'containerPort' || /^[a-z][A-Za-z0-9]*Container$/.test(name)
}

const SOURCES = ['projectDir', 'backendDir', 'frontendDir', 'appName']

/** Values Mundane detects from the others (javaVersion from pom.xml, container names from the folder), applied as defaults. */
export function useDetected(variables: VariableField[], values: Record<string, string>) {
  const wanted = variables.filter((v) => isDetectable(v.name)).map((v) => v.name)
  const key = JSON.stringify([wanted, Object.fromEntries(SOURCES.map((s) => [s, values[s] ?? '']).filter(([, v]) => v))])
  const [debounced, setDebounced] = useState(key)
  useEffect(() => {
    const t = setTimeout(() => setDebounced(key), 400)
    return () => clearTimeout(t)
  }, [key])
  const [names, sources] = JSON.parse(debounced) as [string[], Record<string, string>]
  const detected = useQuery({
    queryKey: ['detect', debounced],
    queryFn: () => api.detect(names, sources),
    enabled: names.length > 0 && Object.keys(sources).length > 0,
    staleTime: 10000,
  })
  return variables.map((v) => {
    const d = detected.data?.[v.name]
    return d && !v.defaultValue ? { ...v, defaultValue: d.value, detectedFrom: d.source } : v
  })
}
