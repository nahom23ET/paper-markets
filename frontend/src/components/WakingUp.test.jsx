import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import WakingUp from './WakingUp.jsx'

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

test('explains a slow first answer, and disappears when it is there', async () => {
  let answer
  function Page() {
    useQuery({ queryKey: ['slow'], queryFn: () => new Promise((resolve) => { answer = resolve }) })
    return <WakingUp />
  }
  render(<QueryClientProvider client={new QueryClient()}><Page /></QueryClientProvider>)
  await act(() => vi.advanceTimersByTimeAsync(2_000))
  expect(screen.queryByRole('status')).not.toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(1_500))
  expect(screen.getByRole('status')).toHaveTextContent('The server is waking up.')
  await act(async () => { answer('done'); await vi.advanceTimersByTimeAsync(10) })
  expect(screen.queryByRole('status')).not.toBeInTheDocument()
})
