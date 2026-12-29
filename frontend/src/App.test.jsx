import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import App from './App.jsx'

test('says that credits are simulated', () => {
  render(<App />)
  expect(screen.getByText(/simulated credits only/i)).toBeInTheDocument()
})
