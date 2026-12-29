import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import App from './App.jsx'
import { guest, market, page, serve } from './test/server.js'

beforeEach(() => window.history.replaceState(null, '', '/'))

test('lists markets with the price to buy each side', async () => {
  serve({ 'GET /auth/me': guest, 'GET /markets': () => page([market()]) })
  render(<App />)
  expect(await screen.findByRole('link', { name: 'Will it rain?' })).toHaveAttribute('href', '/markets/1')
  expect(screen.getByText('41%')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Yes 0.42' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'No 0.60' })).toBeInTheDocument()
  expect(screen.getByText(/simulated credits only/i)).toBeInTheDocument()
})

test('searches after typing stops and keeps the search in the URL', async () => {
  const calls = serve({ 'GET /auth/me': guest, 'GET /markets': () => page([]) })
  render(<App />)
  await userEvent.type(screen.getByRole('searchbox'), 'rain')
  await waitFor(() => expect(window.location.search).toBe('?q=rain'))
  const last = () => calls.filter((c) => c.name === 'GET /markets').at(-1)
  await waitFor(() => expect(last().url.searchParams.get('q')).toBe('rain'))
  const searches = calls.filter((c) => c.name === 'GET /markets')
  expect(searches.length).toBeLessThan(4)
  expect(await screen.findByText(/no open markets match/i)).toBeInTheDocument()
})

test('shows a clear message when the server fails', async () => {
  serve({ 'GET /auth/me': guest, 'GET /markets': () => [400, { detail: 'The request is not valid.', code: 'BAD_REQUEST' }] })
  render(<App />)
  expect(await screen.findByRole('alert')).toHaveTextContent('The request is not valid.')
})
