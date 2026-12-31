import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { guest, market, me, page, serve } from '../test/server.js'

const book = {
  bids: [{ price: 0.4, size: 50 }, { price: 0.39, size: 10 }],
  asks: [{ price: 0.42, size: 30 }],
  fetchedAt: '2026-12-29T00:00:00Z',
  stale: false,
}
const routes = (extra) => ({
  'GET /auth/me': () => me(),
  'GET /markets/1': () => market({ volumeTotal: 5000, description: 'The rules.' }),
  'GET /markets/1/book': () => book,
  'GET /markets/1/history': () => [],
  'GET /portfolio/positions': () => page([]),
  ...extra,
})
const fill = (extra) => ({
  id: 9, marketId: 1, outcome: 'YES', side: 'BUY', requestedQuantity: 10, quantity: 10, price: 0.42, amount: 4.2, realizedPnl: null, ...extra,
})

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=token-1'
  window.history.replaceState(null, '', '/markets/1')
})

test('buys at the price on screen and shows a partial fill', async () => {
  const calls = serve(routes({ 'POST /trades': () => [201, fill({ requestedQuantity: 50, quantity: 30, amount: 12.6 })] }))
  render(<App />)
  const shares = await screen.findByLabelText('Shares')
  await userEvent.clear(shares)
  await userEvent.type(shares, '50')
  await userEvent.click(await screen.findByRole('button', { name: 'Buy Yes' }))
  expect(await screen.findByText(/Only 30 of 50 were available/)).toBeInTheDocument()
  const trade = calls.find((c) => c.name === 'POST /trades')
  expect(trade.body).toEqual({ marketId: 1, outcome: 'YES', side: 'BUY', quantity: 50, limitPrice: 0.42 })
  expect(trade.headers['Idempotency-Key']).toMatch(/^[\w-]{36}$/)
})

test('the No side mirrors the book', async () => {
  window.history.replaceState(null, '', '/markets/1?outcome=NO')
  serve(routes())
  render(<App />)
  const asks = await screen.findAllByTestId('ask')
  expect(asks.map((row) => within(row).getAllByRole('cell')[0].textContent)).toEqual(['0.61', '0.60'])
})

test('trying again after a network failure reuses the idempotency key, a new trade does not', async () => {
  let fail = true
  const calls = serve(routes({
    'POST /trades': () => {
      if (fail) throw new TypeError('network')
      return [201, fill()]
    },
  }))
  render(<App />)
  const buy = await screen.findByRole('button', { name: 'Buy Yes' })
  await userEvent.click(buy)
  expect(await screen.findByRole('alert')).toHaveTextContent('cannot be reached')
  fail = false
  await userEvent.click(buy)
  await screen.findByText(/Bought 10 Yes/)
  await userEvent.click(buy)
  await screen.findByText(/Bought 10 Yes/)
  const keys = calls.filter((c) => c.name === 'POST /trades').map((c) => c.headers['Idempotency-Key'])
  expect(keys).toHaveLength(3)
  expect(keys[1]).toBe(keys[0])
  expect(keys[2]).not.toBe(keys[0])
})

test('guests are asked to log in', async () => {
  serve(routes({ 'GET /auth/me': guest }))
  render(<App />)
  expect(await screen.findByRole('link', { name: 'Log in to trade' })).toBeInTheDocument()
})

test('a stale price cannot be traded', async () => {
  serve(routes({ 'GET /markets/1/book': () => ({ ...book, stale: true }) }))
  render(<App />)
  expect(await screen.findByText(/Waiting for a fresh price/)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Buy Yes' })).toBeDisabled()
})

test('an unknown market offers a way back instead of trying again', async () => {
  serve({ 'GET /auth/me': guest, 'GET /markets/1': () => [404, { code: 'NOT_FOUND', detail: 'This market was not found.' }] })
  render(<App />)
  expect(await screen.findByRole('link', { name: 'Back to markets' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument()
})

test('the ticket separates profit from what comes back, and counts only the shares on offer', async () => {
  serve(routes())
  render(<App />)
  const shares = await screen.findByLabelText('Shares')
  const value = (label) => screen.getByText(label).nextElementSibling
  await screen.findByRole('button', { name: 'Buy Yes' })
  expect(value('Cost')).toHaveTextContent(/^4\.20$/)
  expect(value('Profit if Yes')).toHaveTextContent(/^\+5\.80$/)
  expect(value('Total back if Yes')).toHaveTextContent(/^10\.00$/)
  expect(value('Loss if No')).toHaveTextContent(/^-4\.20$/)

  await userEvent.clear(shares)
  await userEvent.type(shares, '500')
  expect(screen.getByText(/^Only 30 of 500 shares can be bought/)).toBeInTheDocument()
  expect(value('Cost')).toHaveTextContent(/^12\.60$/)
  expect(value('Profit if Yes')).toHaveTextContent(/^\+17\.40$/)
  expect(value('Total back if Yes')).toHaveTextContent(/^30\.00$/)

  await userEvent.click(screen.getByRole('button', { name: 'Sell' }))
  expect(screen.getByText(/^Only 50 of 500 shares can be sold/)).toBeInTheDocument()
  expect(value('You receive')).toHaveTextContent(/^20\.00$/)
  expect(screen.queryByText('Profit if Yes')).not.toBeInTheDocument()
})
