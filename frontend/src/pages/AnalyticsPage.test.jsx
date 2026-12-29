import { render, screen, within } from '@testing-library/react'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { me, serve } from '../test/server.js'

beforeEach(() => window.history.replaceState(null, '', '/analytics'))

test('shows win rate, Brier score and the calibration table', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /analytics': () => ({
      closedPositions: 3, wins: 2, winRate: 0.6667, forecasts: 3, brierScore: 0.4571,
      calibration: [{ from: 0.7, to: 0.8, forecasts: 2, averageEntryPrice: 0.72, averageResult: 0.5 }],
    }),
  })
  render(<App />)
  expect(await screen.findByText('67%')).toBeInTheDocument()
  expect(screen.getByText('0.457')).toBeInTheDocument()
  const table = screen.getByRole('region', { name: 'Calibration' })
  expect(within(table).getByRole('row', { name: '0.70 to 0.80 2 0.72 50%' })).toBeInTheDocument()
})

test('explains the empty state to a new user', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /analytics': () => ({ closedPositions: 0, wins: 0, winRate: null, forecasts: 0, brierScore: null, calibration: [] }),
  })
  render(<App />)
  expect(await screen.findByText(/once markets you bought are resolved/)).toBeInTheDocument()
})
