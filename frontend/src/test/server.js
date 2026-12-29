import { vi } from 'vitest'

/**
 * Answers fetch calls from a table such as { 'GET /markets': () => ({...}) }.
 * A handler gets ({ url, body, headers }) and returns data, or [status, data].
 * Longer paths are matched first. Unknown calls fail the test loudly.
 */
export function serve(routes) {
  const calls = []
  const keys = Object.keys(routes).sort((a, b) => b.length - a.length)
  vi.stubGlobal('fetch', async (input, options = {}) => {
    const url = new URL(input, 'http://localhost')
    const method = options.method ?? 'GET'
    const name = method + ' ' + url.pathname.replace('/api/v1', '')
    const call = { name, url, headers: options.headers ?? {}, body: options.body && JSON.parse(options.body) }
    calls.push(call)
    const key = keys.find((k) => k === name)
    if (!key) throw new Error('No test answer for ' + name)
    const result = routes[key](call)
    const [status, data] = Array.isArray(result) && typeof result[0] === 'number' ? result : [200, result]
    return new Response(data === undefined ? null : JSON.stringify(data), { status })
  })
  return calls
}

export const page = (items, extra = {}) => ({
  items, page: 0, size: 24, totalItems: items.length, totalPages: 1, ...extra,
})

export const market = (extra = {}) => ({
  id: 1, source: 'KALSHI', title: 'Will it rain?', category: 'CLIMATE', yesLabel: 'Yes', noLabel: 'No',
  status: 'OPEN', yesBid: 0.4, yesAsk: 0.42, lastPrice: 0.41, volume24h: 1234, closesAt: '2027-01-01T00:00:00Z',
  ...extra,
})

export const guest = () => [401, { code: 'UNAUTHENTICATED', detail: 'Please log in first.' }]

export const me = (extra = {}) => ({ username: 'alice', balance: 10000, practiceAvailable: 10000, ...extra })
