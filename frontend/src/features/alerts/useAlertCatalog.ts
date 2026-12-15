import { useQuery } from '@tanstack/react-query'
import { useMemo } from 'react'
import { listAlerts, listDetectionRules, type DetectionRule, type SecurityAlert } from './alert-api'

export const alertsKey = ['alerts']
export type AlertRow = SecurityAlert & { rule?: DetectionRule }

export function useAlertCatalog() {
  const alerts = useQuery({ queryKey: alertsKey, queryFn: ({ signal }) => listAlerts(signal) })
  const rules = useQuery({
    queryKey: ['detection-rules'],
    queryFn: ({ signal }) => listDetectionRules(signal),
    staleTime: Infinity,
  })
  const rows = useMemo(() => {
    const byCode = new Map(rules.data?.map(rule => [rule.code, rule]))
    return (alerts.data ?? []).map(alert => ({ ...alert, rule: alert.signal?.rule ?? byCode.get(alert.ruleCode) }))
      .sort((a, b) => Date.parse(b.windowStart) - Date.parse(a.windowStart))
  }, [alerts.data, rules.data])
  return { alerts, rules, rows }
}
