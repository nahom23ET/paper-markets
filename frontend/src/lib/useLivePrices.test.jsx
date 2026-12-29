import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { IDLE_AFTER, useLivePrices } from './useLivePrices.js'

vi.mock('./api.js', () => ({ serverAwake: () => Promise.resolve() }))

let open

beforeEach(() => {
  vi.useFakeTimers()
  open = new Set()
  vi.stubGlobal(
    'EventSource',
    class {
      constructor() {
        open.add(this)
      }
      addEventListener() {}
      close() {
        open.delete(this)
      }
    },
  )
})
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

test('the stream stops when nobody touches the page, and returns with the visitor', async () => {
  const { unmount } = renderHook(() => useLivePrices([1, 2]))
  await act(() => vi.advanceTimersByTimeAsync(0))
  expect(open.size).toBe(1)
  await act(() => vi.advanceTimersByTimeAsync(IDLE_AFTER))
  expect(open.size).toBe(0)
  window.dispatchEvent(new Event('pointermove'))
  await act(() => vi.advanceTimersByTimeAsync(0))
  expect(open.size).toBe(1)
  unmount()
  expect(open.size).toBe(0)
})
