import { render, screen } from '@testing-library/react'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { me, page, serve } from '../test/server.js'

beforeEach(() => window.history.replaceState(null, '', '/leaderboard'))

test('lists traders and marks my own row', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /leaderboard': () => page([
      { rank: 1, username: 'bob', accountValue: 10480, profit: 480 },
      { rank: 2, username: 'alice', accountValue: 9480, profit: -520 },
    ]),
  })
  render(<App />)
  expect(await screen.findByRole('row', { name: '1 bob 10,480.00 +480.00' })).toBeInTheDocument()
  expect(await screen.findByRole('row', { name: '2 alice (you) 9,480.00 -520.00' })).toBeInTheDocument()
})
