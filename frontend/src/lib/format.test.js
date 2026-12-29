import { expect, test } from 'vitest'
import { buyPrices, chance, formatChance, formatPrice, formatSigned } from './format.js'

test('chance is the middle of the quote and falls back to the last trade', () => {
  expect(chance({ yesBid: 0.4, yesAsk: 0.5 })).toBeCloseTo(0.45)
  expect(chance({ yesBid: null, yesAsk: 0.001, lastPrice: 0.002 })).toBe(0.002)
  expect(chance({})).toBeNull()
})

test('very likely and very unlikely are never rounded to certain', () => {
  expect(formatChance(0.997)).toBe('>99%')
  expect(formatChance(0.001)).toBe('<1%')
  expect(formatChance(1)).toBe('100%')
  expect(formatChance(null)).toBe('-')
})

test('prices keep the digits they need', () => {
  expect(formatPrice(0.5)).toBe('0.50')
  expect(formatPrice(0.997)).toBe('0.997')
  expect(formatPrice(1 - 0.4)).toBe('0.60')
  expect(buyPrices({ yesBid: null, yesAsk: 0.3 })).toEqual({ yes: 0.3, no: null })
})

test('gains carry a plus sign', () => {
  expect(formatSigned(3)).toBe('+3.00')
  expect(formatSigned(-3)).toBe('-3.00')
})

test('a wide quote says little, so the last trade counts, within the quote', () => {
  expect(chance({ yesBid: 0.02, yesAsk: 0.12, lastPrice: 0.03 })).toBe(0.03)
  expect(chance({ yesBid: 0.02, yesAsk: 0.12, lastPrice: 0.5 })).toBe(0.12)
  expect(chance({ yesBid: 0.02, yesAsk: 0.12 })).toBeCloseTo(0.07)
})
