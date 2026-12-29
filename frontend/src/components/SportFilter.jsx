import { useQuery } from '@tanstack/react-query'
import { api } from '../lib/api.js'
import { SPORTS } from '../lib/markets.js'

/** The sports that have open markets now, each with its number of questions. */
export default function SportFilter({ value, onChange }) {
  const sports = useQuery({
    queryKey: ['markets', 'sports'],
    queryFn: ({ signal }) => api.get('/markets/sports', { signal }),
    staleTime: 60_000,
  })
  const open = (sports.data ?? []).filter((s) => SPORTS[s.sport])
  if (open.length === 0) return null
  // "Other sports" always comes last. A chosen sport stays visible when its last market closes.
  const shown = [...open.filter((s) => s.sport !== 'OTHER'), ...open.filter((s) => s.sport === 'OTHER')]
  if (value && !shown.some((s) => s.sport === value)) shown.push({ sport: value, openMarkets: 0 })
  return (
    <div className="-mx-4 mb-4 flex gap-1.5 overflow-x-auto px-4 py-1 [scrollbar-width:none]" role="group" aria-label="Sport">
      {[{ sport: '' }, ...shown].map(({ sport, openMarkets }) => (
        <button
          key={sport}
          type="button"
          aria-pressed={value === sport}
          onClick={() => onChange(sport)}
          className={
            'flex min-h-10 items-center gap-2 rounded-full border px-4 text-sm font-semibold whitespace-nowrap transition-colors ' +
            (value === sport ? 'border-text text-text' : 'border-line text-muted hover:border-muted hover:text-text')
          }
        >
          {sport ? SPORTS[sport] : 'All sports'}
          {sport && <span className="text-xs font-medium tabular-nums opacity-75">{openMarkets}</span>}
        </button>
      ))}
    </div>
  )
}
