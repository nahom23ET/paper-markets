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

test('a mistake can be corrected without clearing the field, and its message goes away', async () => {
  let taken = true
  const calls = serve({
    'GET /auth/me': guest,
    'GET /markets': () => page([]),
    'POST /auth/signup': () => (taken ? [400, { code: 'VALIDATION_FAILED', errors: { username: 'Not this one.' } }] : [201, me()]),
  })
  render(<App />)
  await fillIn('alice_long_name_2026', 'correct horse battery')
  const username = screen.getByLabelText('Username')
  expect(await screen.findByText('Not this one.')).toBeInTheDocument()
  taken = false

  // Letters go in where the cursor is, even in a name that already has 20.
  await userEvent.type(username, 'XY', { initialSelectionStart: 5, initialSelectionEnd: 5 })
  expect(username).toHaveValue('aliceXY_long_name_2026')
  expect(screen.queryByText('Not this one.')).not.toBeInTheDocument()
  expect(screen.getByText('Use at most 20 characters. This has 22.')).toBeInTheDocument()
  await userEvent.type(username, '{Backspace}{Backspace}{Backspace}{Backspace}{Backspace}7 ')
  expect(username).toHaveValue('aliceXY_long_name7 ')
  expect(username).toBeValid()
  await userEvent.click(screen.getByRole('button', { name: 'Sign up' }))
  await screen.findByTestId('balance')
  expect(calls.findLast((c) => c.name === 'POST /auth/signup').body.username).toBe('aliceXY_long_name7')
})

test('an email address in the username is explained while typing', async () => {
  serve({ 'GET /auth/me': guest })
  render(<App />)
  const username = await screen.findByLabelText('Username')
  await userEvent.type(username, 'sampleperson@example.com')
  expect(username).toHaveValue('sampleperson@example.com')
  expect(screen.getByText('Pick a username here, not an email address.')).toBeInTheDocument()
  await userEvent.type(username, '{Backspace}'.repeat(12))
  expect(username).toHaveValue('sampleperson')
  expect(username).toBeValid()
})

test('a failed log in is forgotten once the password is changed', async () => {
  window.history.replaceState(null, '', '/login')
  serve({ 'GET /auth/me': guest, 'POST /auth/login': () => [401, { code: 'BAD_CREDENTIALS', detail: 'Wrong username or password.' }] })
  render(<App />)
  await fillIn('alice', 'wrong password')
  expect(await screen.findByRole('alert')).toHaveTextContent('Wrong username or password.')
  await userEvent.type(screen.getByLabelText('Password'), '{Backspace}')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})
