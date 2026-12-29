import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import App from '../App.jsx'
import { guest, me, page, serve } from '../test/server.js'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=token-1'
  window.history.replaceState(null, '', '/signup')
})

async function fillIn(username, password) {
  await userEvent.type(await screen.findByLabelText('Username'), username)
  await userEvent.type(screen.getByLabelText('Password'), password)
  await userEvent.click(screen.getByRole('button', { name: /sign up|log in/i }))
}

test('signing up sends the CSRF token and shows the starting credits', async () => {
  const calls = serve({
    'GET /auth/me': guest,
    'GET /markets': () => page([]),
    'POST /auth/signup': () => [201, me()],
  })
  render(<App />)
  await fillIn('alice', 'correct horse battery')
  expect(await screen.findByTestId('balance')).toHaveTextContent('10,000.00 credits')
  const signup = calls.find((c) => c.name === 'POST /auth/signup')
  expect(signup.headers['X-XSRF-TOKEN']).toBe('token-1')
  expect(signup.body).toEqual({ username: 'alice', password: 'correct horse battery' })
})

test('server-side field errors appear next to their field', async () => {
  serve({
    'GET /auth/me': guest,
    'POST /auth/signup': () => [400, { code: 'VALIDATION_FAILED', errors: { password: 'Use 10 to 72 characters.' } }],
  })
  render(<App />)
  await fillIn('alice', 'short')
  expect(await screen.findByText('Use 10 to 72 characters.')).toBeInTheDocument()
  expect(screen.getByLabelText('Password')).toBeInvalid()
})

test('logging out returns to the guest view', async () => {
  window.history.replaceState(null, '', '/')
  serve({ 'GET /auth/me': () => me(), 'GET /markets': () => page([]), 'POST /auth/logout': () => [204] })
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Log out' }))
  expect(await screen.findByRole('link', { name: 'Sign up' })).toBeInTheDocument()
})
