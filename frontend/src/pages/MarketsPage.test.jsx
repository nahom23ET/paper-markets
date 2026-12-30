import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import App from '../App.jsx'
import { guest, market, me, page, serve } from '../test/server.js'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=token-1'
  window.scrollTo = vi.fn()
  window.history.replaceState(null, '', '/')
})

const markets = (answer = () => page([market()])) => serve({ 'GET /auth/me': guest, 'GET /markets': answer, 'GET /markets/hot': () => [], 'GET /markets/sports': () => [] })
const lastSearch = (calls) => Object.fromEntries(calls.filter((c) => c.name === 'GET /markets').at(-1).url.searchParams)

test('the logo clears a search, also in the search box', async () => {
  window.history.replaceState(null, '', '/?q=fed')
  const calls = markets()
  render(<App />)
  const box = screen.getByRole('searchbox')
  expect(box).toHaveValue('fed')
  await userEvent.click(screen.getByRole('link', { name: 'Paper Markets' }))
  expect(box).toHaveValue('')
  await waitFor(() => expect(lastSearch(calls).q).toBeUndefined())
})

test('choosing a category right after typing keeps both', async () => {
  const calls = markets()
  render(<App />)
  await userEvent.type(screen.getByRole('searchbox'), 'fed')
  await userEvent.click(screen.getByRole('button', { name: 'Politics' }))
  await new Promise((done) => setTimeout(done, 400))
  expect(lastSearch(calls)).toMatchObject({ q: 'fed', category: 'POLITICS' })
  expect(screen.getByRole('searchbox')).toHaveValue('fed')
})

test('typing searches by itself after a moment', async () => {
  const calls = markets()
  render(<App />)
  await userEvent.type(screen.getByRole('searchbox'), 'rain')
  await waitFor(() => expect(lastSearch(calls).q).toBe('rain'))
  expect(window.location.search).toBe('?q=rain')
})

test('nonsense in the address falls back to the defaults', async () => {
  window.history.replaceState(null, '', '/?category=NOPE&sort=NOPE&source=NOPE&page=-3')
  const calls = markets()
  render(<App />)
  expect(await screen.findByText('Will it rain?')).toBeInTheDocument()
  expect(lastSearch(calls)).toEqual({ sort: 'VOLUME', page: '0', size: '24' })
})

test('a page after the last one goes to the last one', async () => {
  window.history.replaceState(null, '', '/?page=99999')
  const calls = markets(({ url }) => {
    const wanted = Number(url.searchParams.get('page'))
    return page(wanted > 2 ? [] : [market()], { page: wanted, totalPages: 3 })
  })
  render(<App />)
  expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
  expect(lastSearch(calls).page).toBe('2')
})

test('the next page starts at the top', async () => {
  markets(() => page([market()], { totalPages: 3 }))
  render(<App />)
  const next = await screen.findByRole('button', { name: 'Next' })
  window.scrollTo.mockClear()
  await userEvent.click(next)
  expect(window.scrollTo).toHaveBeenCalledWith(0, 0)
})

test('explains why a demo could not start', async () => {
  serve({
    'GET /auth/me': guest, 'GET /markets': () => page(Array.from({ length: 6 }, (_, i) => market({ id: i + 1 }))),
    'GET /markets/hot': () => [],
    'POST /auth/demo': () => [503, { code: 'DEMO_NOT_READY', detail: 'The demo is still being prepared.' }],
  })
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Try the demo' }))
  expect(await screen.findByText('The demo is still being prepared.')).toBeInTheDocument()
})

test('a visitor starts a demo without a form and lands on its portfolio', async () => {
  let started = false
  window.history.replaceState(null, '', '/login')
  serve({
    'GET /auth/me': () => (started ? me({ username: 'demo-1', demo: true }) : guest()),
    'POST /auth/demo': () => {
      started = true
      return [201, me({ username: 'demo-1', demo: true })]
    },
    'GET /portfolio': () => ({ cash: 9000, positionsValue: 1500, equity: 10500, unrealizedPnl: 20, realizedPnl: 480 }),
    'GET /portfolio/history': () => [{ at: '2026-12-01T00:00:00Z', value: 10000 }, { at: '2026-12-29T00:00:00Z', value: 10500 }],
    'GET /portfolio/positions': () => page([]),
    'GET /portfolio/payouts': () => page([]),
    'GET /portfolio/trades': () => page([]),
  })
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: /Try the demo/ }))
  expect(await screen.findByText('This is your own demo account.', {}, { timeout: 8000 })).toBeInTheDocument()
  expect(screen.getByText('Demo account')).toBeInTheDocument()
  expect(window.location.pathname).toBe('/portfolio')
})

test('sports can be narrowed down to one sport, and other categories forget it', async () => {
  const calls = serve({
    'GET /auth/me': guest, 'GET /markets': () => page([market()]), 'GET /markets/hot': () => [],
    'GET /markets/sports': () => [{ sport: 'OTHER', openMarkets: 9 }, { sport: 'BASKETBALL', openMarkets: 7 }],
  })
  render(<App />)
  expect(screen.queryByRole('group', { name: 'Sport' })).not.toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Sports' }))
  const sports = await screen.findByRole('group', { name: 'Sport' })
  expect([...sports.children].map((b) => b.textContent)).toEqual(['All sports', 'Basketball7', 'Other sports9'])
  await userEvent.click(screen.getByRole('button', { name: /Basketball/ }))
  await waitFor(() => expect(lastSearch(calls)).toMatchObject({ category: 'SPORTS', sport: 'BASKETBALL' }))
  await userEvent.click(screen.getByRole('button', { name: 'Politics' }))
  await waitFor(() => expect(lastSearch(calls).category).toBe('POLITICS'))
  expect(lastSearch(calls).sport).toBeUndefined()
})

test('the home page shows several hot questions, and does not repeat them below', async () => {
  const hot = [1, 2, 3].map((id) => market({ id, title: 'Hot ' + id, imageUrl: `https://example.com/${id}.png` }))
  serve({
    'GET /auth/me': guest, 'GET /markets/hot': () => hot,
    'GET /markets': () => page([hot[0], market({ id: 9, title: 'Calm' })]),
  })
  render(<App />)
  expect(await screen.findByRole('region', { name: 'Hottest right now' })).toBeInTheDocument()
  expect(screen.getAllByText(/^Hot \d$/)).toHaveLength(3)
  expect(screen.getByText('Calm')).toBeInTheDocument()
})

test('a visitor sees the demo button before anything else on the home page, a user does not', async () => {
  const hot = [1, 2, 3].map((id) => market({ id, title: 'Hot ' + id }))
  const answers = { 'GET /markets': () => page([market({ id: 9 })]), 'GET /markets/hot': () => hot }
  serve({ ...answers, 'GET /auth/me': guest })
  const { unmount } = render(<App />)
  const picks = await screen.findByRole('region', { name: 'Hottest right now' })
  const demo = screen.getByRole('button', { name: 'Try the demo' })
  expect(demo.compareDocumentPosition(picks) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  unmount()

  serve({ ...answers, 'GET /auth/me': () => me() })
  render(<App />)
  await screen.findByTestId('balance')
  await screen.findByRole('region', { name: 'Hottest right now' })
  expect(screen.queryByRole('button', { name: 'Try the demo' })).not.toBeInTheDocument()
})

test('a game shows both teams, and a logo that does not load makes way for the next choice', async () => {
  const game = market({ category: 'SPORTS', logoUrl: 'https://example.com/a.png', otherLogoUrl: 'https://example.com/b.png', imageUrl: 'https://example.com/league.png' })
  markets(() => page([game]))
  const { container } = render(<App />)
  await screen.findByText(game.title)
  const shown = () => [...container.querySelectorAll('article img')].map((img) => img.src.split('/').at(-1))
  expect(shown()).toEqual(['a.png', 'b.png'])
  fireEvent.error(container.querySelector('article img'))
  expect(shown()).toEqual(['b.png'])
  fireEvent.error(container.querySelector('article img'))
  expect(shown()).toEqual(['league.png'])
  fireEvent.error(container.querySelector('article img'))
  expect(shown()).toEqual([])
})
