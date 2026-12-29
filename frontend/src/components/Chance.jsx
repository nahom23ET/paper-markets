import { useState } from 'react'

/** Text that lights up green or red for a moment when its number changes. */
export function Live({ value, children }) {
  const [seen, setSeen] = useState({ value, move: '' })
  if (seen.value !== value) {
    setSeen({ value, move: value > seen.value ? 'animate-up' : 'animate-down' })
  }
  return <span key={value} className={seen.move}>{children}</span>
}

/** One thin line, divided where the chance is. It slides as the price moves. */
export function OddsBar({ value }) {
  return (
    <div aria-hidden="true" className="flex h-1 gap-0.5 overflow-hidden rounded-full">
      <span className="bg-yes transition-[width] duration-700" style={{ width: (value ?? 0.5) * 100 + '%' }} />
      <span className="bg-no flex-1" />
    </div>
  )
}
