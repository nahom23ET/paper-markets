import { afterEach, beforeEach, expect, test, vi } from 'vitest'

let api
let answers

beforeEach(async () => {
  vi.resetModules()
  answers = []
  vi.stubGlobal(
    'fetch',
    vi.fn(() => new Promise((resolve, reject) => answers.push({ resolve: () => resolve(new Response('{}')), reject }))),
  )
  api = (await import('./api.js')).api
})
afterEach(() => vi.unstubAllGlobals())

const settle = () => new Promise((resolve) => setTimeout(resolve))

test('one request wakes the server, the others follow together', async () => {
  const all = Promise.all([api.get('/a'), api.get('/b'), api.get('/c')])
  await settle()
  expect(fetch).toHaveBeenCalledTimes(1)
  answers[0].resolve()
  await settle()
  expect(fetch).toHaveBeenCalledTimes(3)
  answers.slice(1).forEach((a) => a.resolve())
  await all
})

test('when the first request fails, the next one still goes out', async () => {
  const first = api.get('/a')
  const second = api.get('/b')
  await settle()
  answers[0].reject(new TypeError('offline'))
  await expect(first).rejects.toMatchObject({ code: 'NETWORK' })
  await settle()
  answers[1].resolve()
  await expect(second).resolves.toEqual({})
})
