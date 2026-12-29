import { useQuery } from '@tanstack/react-query'
import { api } from '../lib/api.js'
import { formatChance } from '../lib/format.js'

/** A light chart of its own, so the home page does not have to load the chart library. */
export default function Trend({ marketId, now }) {
  const history = useQuery({
    queryKey: ['history', marketId, 'WEEK'],
    queryFn: ({ signal }) => api.get(`/markets/${marketId}/history?range=WEEK`, { signal }),
    staleTime: 60_000,
  })
  const points = (history.data ?? []).map((p) => ({ time: new Date(p.at).getTime(), price: p.price }))
  if (points.length < 2) return <div className="h-32" />
  const prices = [...points.map((p) => p.price), now]
  const [low, high] = [Math.min(...prices), Math.max(...prices)]
  const pad = Math.max((high - low) * 0.12, 0.01)
  const [start, end] = [points[0].time, points.at(-1).time]
  const x = (time) => ((time - start) / (end - start)) * 100
  const y = (price) => (1 - (price - low + pad) / (high - low + 2 * pad)) * 100
  const line = points.map((p, i) => (i ? `H${x(p.time)}V${y(p.price)}` : `M0 ${y(p.price)}`)).join('') + `V${y(now)}`
  return (
    <figure aria-label={`The last 7 days: between ${formatChance(low)} and ${formatChance(high)}`}>
      <div className="relative mr-1.5 h-28">
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true" className="size-full overflow-visible">
          {[y(high), y(low)].map((at) => (
            <path key={at} d={`M0 ${at}H100`} className="stroke-line" strokeDasharray="2 4" vectorEffect="non-scaling-stroke" />
          ))}
          <path d={line} fill="none" className="stroke-brand" strokeWidth="2" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
        </svg>
        <span className="bg-brand absolute right-0 size-2.5 translate-x-1/2 -translate-y-1/2 rounded-full" style={{ top: y(now) + '%' }} />
      </div>
      <figcaption className="text-muted mt-2 flex justify-between text-[13px]">
        <span>Last 7 days</span>
        <span>Low {formatChance(low)}, high {formatChance(high)}</span>
      </figcaption>
    </figure>
  )
}
