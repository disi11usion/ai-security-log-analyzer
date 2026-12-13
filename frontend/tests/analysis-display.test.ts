import { expect, test } from 'bun:test'
import { elapsedMilliseconds, resolveAlert } from '../src/features/analysis/analysis-display'

const alerts = [{ id: 'latest' }, { id: 'selected' }]

test('opens the newest alert by default and respects explicit selection', () => {
  expect(resolveAlert([])).toBeUndefined()
  expect(resolveAlert(alerts)).toEqual(alerts[0])
  expect(resolveAlert(alerts, 'selected')).toEqual(alerts[1])
})

test('does not substitute a different alert for an inaccessible or obsolete link', () => {
  expect(resolveAlert(alerts, 'missing')).toBeUndefined()
  expect(resolveAlert(alerts, '')).toBeUndefined()
})

test('measures queue-to-completion time across UTC offsets', () => {
  expect(elapsedMilliseconds({
    createdAt: '2026-12-06T18:00:00.100+11:00', completedAt: '2026-12-06T07:00:01.250Z',
  })).toBe(1150)
})

test('omits durations for unfinished or inconsistent records', () => {
  for (const completedAt of [null, 'invalid', '2026-12-06T06:59:59Z']) {
    expect(elapsedMilliseconds({ createdAt: '2026-12-06T07:00:00Z', completedAt })).toBeNull()
  }
})
