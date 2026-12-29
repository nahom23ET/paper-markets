import { expect, test } from 'vitest'
import { labelTime, timeTicks, valueTicks } from './ticks.js'

test('value ticks are round and contain every value', () => {
  expect(valueTicks([10000, 10410])).toEqual([10000, 10200, 10400, 10600])
  expect(valueTicks([9998.4, 10000])).toEqual([9998, 9999, 10000])
  expect(valueTicks([10000, 10000])).toEqual([10000, 10001])
})

test('time ticks never repeat a label', () => {
  const start = new Date('2026-12-01T00:00:00Z').getTime()
  for (const span of [0, 60_000, 3 * 86_400_000, 30 * 86_400_000]) {
    const labels = timeTicks([{ time: start }], span).map((time) => labelTime(time, span))
    expect(new Set(labels).size).toBe(labels.length)
  }
})
