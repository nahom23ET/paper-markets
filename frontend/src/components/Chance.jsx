import { useState } from 'react'
import { formatChance } from '../lib/format.js'

/** Text that lights up green or red for a moment when its number changes. */
export function Live({ value, children }) {
  const [seen, setSeen] = useState({ value, move: '' })
  if (seen.value !== value) {
    setSeen({ value, move: value > seen.value ? 'animate-up' : 'animate-down' })
  }
  return <span key={value} className={seen.move}>{children}</span>
}

const ARC = 'M6 32a26 26 0 0 1 52 0'

/** A half-circle dial from 0% to 100%. */
export default function Chance({ value }) {
  return (
    <div className="relative w-16 shrink-0 text-center">
      <svg viewBox="0 0 64 36" aria-hidden="true" fill="none" strokeWidth="5" strokeLinecap="round">
        <path d={ARC} className="stroke-raised" />
        {value > 0 && (
          <path d={ARC} pathLength="100" strokeDasharray={`${Math.max(value * 100, 0.1)} 200`}
            className="stroke-yes transition-[stroke-dasharray] duration-700" />
        )}
      </svg>
      <div className="-mt-4 text-base leading-none font-bold tabular-nums"><Live value={value}>{formatChance(value)}</Live></div>
      <div className="text-muted mt-1 text-xs">chance</div>
    </div>
  )
}
