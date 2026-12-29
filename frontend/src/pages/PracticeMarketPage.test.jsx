import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { me, page, serve } from '../test/server.js'

const detail = {
  market: {
    id: 5, marketId: 1, title: 'Will it rain?', yesLabel: 'Yes', noLabel: 'No', status: 'OPEN', openPairs: 30,
    realYesBid: 0.4, realYesAsk: 0.42, closesAt: '2027-01-01T00:00:00Z',
  },
  bids: [{ price: 0.4, size: 20 }], asks: [{ price: 0.45, size: 5 }], recentFills: [],
}
const order = (extra) => ({
  id: 7, practiceMarketId: 5, outcome: 'YES', side: 'BUY', price: 0.45, quantity: 10, filled: 5, status: 'OPEN', cancelReason: null, ...extra,
})

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=token-1'
  window.history.replaceState(null, '', '/practice/5')
})

test('places a limit order, explains a partial fill, and cancels the rest', async () => {
  let mine = []
  const calls = serve({
    'GET /auth/me': () => me(),
    'GET /practice/markets/5': () => detail,
    'GET /practice/positions': () => page([]),
    'GET /practice/orders': () => page(mine),
    'POST /practice/orders': () => {
      mine = [order()]
      return [201, order()]
    },
    'DELETE /practice/orders/7': () => {
      mine = [order({ status: 'CANCELLED' })]
      return mine[0]
    },
  })
  render(<App />)
  const price = await screen.findByLabelText('Price')
  await userEvent.clear(price)
  await userEvent.type(price, '0.45')
  expect(screen.getByText('4.50')).toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: 'Buy Yes at 0.45' }))
  expect(await screen.findByText(/5 of 10 Yes filled. The rest waits/)).toBeInTheDocument()
  expect(calls.find((c) => c.name === 'POST /practice/orders').body).toEqual({
    practiceMarketId: 5, outcome: 'YES', side: 'BUY', price: 0.45, quantity: 10,
  })
  await userEvent.click(await screen.findByRole('button', { name: 'Cancel order 7' }))
  await waitFor(() => expect(screen.getByText('Cancelled')).toBeInTheDocument())
})

test('refuses prices outside 0.01 to 0.99', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /practice/markets/5': () => detail,
    'GET /practice/positions': () => page([]),
    'GET /practice/orders': () => page([]),
  })
  render(<App />)
  const price = await screen.findByLabelText('Price')
  for (const bad of ['1.00', '0', '0.00', 'abc']) {
    await userEvent.clear(price)
    await userEvent.type(price, bad)
    expect(await screen.findByRole('button', { name: /^Buy Yes/ })).toBeDisabled()
  }
})

test('starts at a price that would trade, and marks the prices of bots', async () => {
  serve({
    'GET /auth/me': () => me(),
    'GET /practice/markets/5': () => ({ ...detail, asks: [{ price: 0.45, size: 5, bots: true }] }),
    'GET /practice/positions': () => page([]),
    'GET /practice/orders': () => page([]),
  })
  render(<App />)
  const price = await screen.findByLabelText('Price')
  expect(price).toHaveValue('0.45')
  await userEvent.click(screen.getByRole('button', { name: 'No' }))
  expect(price).toHaveValue('0.60')
  expect(screen.getAllByText('bot')).toHaveLength(1)
  await userEvent.clear(price)
  expect(price).toHaveValue('')
})
