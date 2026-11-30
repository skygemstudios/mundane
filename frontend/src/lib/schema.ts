import type { InputDefinition, JsonSchema } from '../api/types'

/** Body pre-filled with the defaults declared in an engine's JSON Schema. */
export function defaultsFromSchema(schema: JsonSchema): Record<string, unknown> {
  const out: Record<string, unknown> = {}
  for (const [key, prop] of Object.entries(schema.properties ?? {})) {
    if (prop.default !== undefined) out[key] = structuredClone(prop.default)
    else if (prop.type === 'string' && schema.required?.includes(key)) out[key] = ''
  }
  return out
}

/** Property keys in the order requested by uiSchema["ui:order"], then the rest. */
export function orderedKeys(schema: JsonSchema, uiSchema: Record<string, unknown>): string[] {
  const keys = Object.keys(schema.properties ?? {})
  const order = (uiSchema['ui:order'] as string[] | undefined) ?? []
  return [...order.filter((k) => keys.includes(k)), ...keys.filter((k) => !order.includes(k))]
}

/** Sample value map for inputs (uses their defaults). */
export function sampleInputs(inputs: InputDefinition[]): Record<string, unknown> {
  return Object.fromEntries(inputs.map((i) => [i.name, i.defaultValue ?? '']))
}
