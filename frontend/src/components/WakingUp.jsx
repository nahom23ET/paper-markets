import { useIsFetching, useIsMutating } from '@tanstack/react-query'
import { useEffect, useState } from 'react'

const PATIENCE = 3_000

/** The free server sleeps when nobody visits. Whoever wakes it up should know why nothing happens. */
export default function WakingUp() {
  const waiting = useIsFetching({ predicate: (query) => query.state.data === undefined }) + useIsMutating() > 0
  const [slow, setSlow] = useState(false)
  useEffect(() => {
    if (!waiting) return undefined
    const timer = setTimeout(() => setSlow(true), PATIENCE)
    return () => {
      clearTimeout(timer)
      setSlow(false)
    }
  }, [waiting])
  if (!slow) return null
  return (
    <p role="status" className="border-brand mb-6 rounded-2xl border px-4 py-3 text-sm">
      <strong>The server is waking up.</strong> It sleeps when nobody visits, so the first page can take up to a minute.
    </p>
  )
}
