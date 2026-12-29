import { render, screen, within } from '@testing-library/react'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { guest, me, page, serve } from '../test/server.js'

beforeEach(() => window.history.replaceState(null, '', '/portfolio'))

test('shows value, positions and history', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /portfolio': () => ({ cash: 9948, positionsValue: 49, equity: 9997, unrealizedPnl: -2, realizedPnl: 1.5 }),
    'GET /portfolio/history': () => [{ at: '2026-12-28T00:00:00Z', value: 10000 }, { at: '2026-12-29T00:00:00Z', value: 9997 }],
    'GET /portfolio/positions': () => page([{
      marketId: 1, title: 'Will it rain?', outcomeLabel: 'Yes', marketStatus: 'OPEN', outcome: 'YES', quantity: 50,
      averagePrice: 0.42, cost: 21, markPrice: 0.4, value: 20, unrealizedPnl: -1,
    }]),
    'GET /portfolio/payouts': () => page([{
      marketId: 2, title: 'Did it snow?', outcomeLabel: 'No', outcome: 'NO', quantity: 10, cost: 6, payoutPrice: 1,
      amount: 10, realizedPnl: 4, createdAt: '2026-12-29T00:00:00Z',
    }]),
    'GET /portfolio/trades': () => page([{
      id: 3, marketId: 1, title: 'Will it rain?', outcomeLabel: 'Yes', outcome: 'YES', side: 'SELL', quantity: 50,
      price: 0.45, amount: 22.5, realizedPnl: 1.5, createdAt: '2026-12-29T00:00:00Z',
    }]),
  })
  render(<App />)
  expect(await screen.findByText('9,997.00')).toBeInTheDocument()
  expect(await screen.findByRole('figure', { name: 'Account value over time. It is 9,997.00 credits now.' }, { timeout: 8000 })).toBeInTheDocument()
  expect(screen.queryByText('This is your own demo account.')).not.toBeInTheDocument()
  const positions = await screen.findByRole('region', { name: 'Open positions' })
  expect(within(positions).getByText('-1.00')).toHaveClass('text-no')
  const settled = await screen.findByRole('region', { name: 'Settled markets' })
  expect(within(settled).getByText('+4.00')).toHaveClass('text-yes')
  const history = await screen.findByRole('region', { name: 'Trade history' })
  expect(within(history).getByText('+22.50')).toBeInTheDocument()
})

test('guests are sent to the login page', async () => {
  serve({ 'GET /auth/me': guest })
  render(<App />)
  expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
})

test('a login that ended elsewhere leads to the login page', async () => {
  // This tab still believes it is logged in, but the server no longer does.
  let first = true
  const ended = () => guest()
  serve({
    'GET /auth/me': () => {
      if (!first) return guest()
      first = false
      return me()
    },
    'GET /portfolio': ended, 'GET /portfolio/history': ended, 'GET /portfolio/positions': ended,
    'GET /portfolio/payouts': ended, 'GET /portfolio/trades': ended,
  })
  render(<App />)
  expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
})
