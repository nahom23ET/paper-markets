import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { api } from '../lib/api.js'
import { buyPrices, chance, formatChance, formatCompact, formatDate, formatPrice } from '../lib/format.js'
import { SOURCES } from '../lib/markets.js'
import { Live } from './Chance.jsx'

/** A light chart of its own, so the home page does not have to load the chart library. */
function Trend({ marketId, now }) {
  const history = useQuery({
    queryKey: ['history', marketId, 'WEEK'],
    queryFn: ({ signal }) => api.get(`/markets/${marketId}/history?range=WEEK`, { signal }),
    staleTime: 60_000,
  })
  const points = (history.data ?? []).map((p) => ({ time: new Date(p.at).getTime(), price: p.price }))
  if (points.length < 2) return <div className="h-52 sm:h-72" />
  const prices = [...points.map((p) => p.price), now]
  const [low, high] = [Math.min(...prices), Math.max(...prices)]
  const pad = Math.max((high - low) * 0.12, 0.01)
  const [start, end] = [points[0].time, points.at(-1).time]
  const x = (time) => ((time - start) / (end - start)) * 100
  const y = (price) => (1 - (price - low + pad) / (high - low + 2 * pad)) * 100
  const line = points.map((p, i) => (i ? `H${x(p.time)}V${y(p.price)}` : `M0 ${y(p.price)}`)).join('') + `V${y(now)}`
  return (
    <figure aria-label={`The last 7 days: between ${formatChance(low)} and ${formatChance(high)}`}>
      <div className="relative h-52 sm:h-72">
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true" className="size-full overflow-visible">
          <path d={line + 'V100H0Z'} className="fill-ink/12" />
          <path d={line} fill="none" className="stroke-ink" strokeWidth="3" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
        </svg>
        <span className="bg-ink ring-ink/20 absolute right-0 size-3.5 translate-x-1/2 -translate-y-1/2 rounded-full ring-6" style={{ top: y(now) + '%' }} />
      </div>
      <figcaption className="border-ink/25 mt-0 flex justify-between border-t pt-2 text-sm font-medium">
        <span>Last 7 days</span>
        <span>Low {formatChance(low)}, high {formatChance(high)}</span>
      </figcaption>
    </figure>
  )
}

export default function Featured({ market, quote }) {
  const now = quote ? { ...market, ...quote } : market
  const value = chance(now)
  const prices = buyPrices(now)
  const url = '/markets/' + market.id
  const button = 'flex min-h-12 min-w-0 flex-1 items-center justify-between gap-3 rounded-xl px-4 font-bold transition-transform hover:-translate-y-0.5 '
  return (
    <section aria-label="Most traded open question" className="bleed bg-brand text-ink -mt-6 mb-8 py-8 sm:py-10">
      <div className="grid items-end gap-x-14 gap-y-8 lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
        <div className="min-w-0">
          <p className="font-medium">
            {SOURCES[market.source]} · {formatCompact(market.volume24h)} traded today · closes {formatDate(market.closesAt)}
          </p>
          <h2 className="mt-3 text-3xl leading-[1.08] font-extrabold tracking-tight sm:text-[2.6rem]">
            <Link to={url} className="underline-offset-4 hover:underline">{market.title}</Link>
          </h2>
          <p className="mt-5 flex items-baseline gap-3">
            <span className="text-7xl leading-none font-extrabold tracking-tighter tabular-nums sm:text-8xl">{formatChance(value)}</span>
            <span className="text-lg leading-tight font-semibold">chance of {market.yesLabel}</span>
          </p>
          <div className="mt-6 flex max-w-md gap-2">
            <Link to={url + '?outcome=YES'} className={button + 'bg-ink text-yes'}>
              <span className="truncate">{market.yesLabel}</span> <span className="tabular-nums"><Live value={prices.yes}>{formatPrice(prices.yes)}</Live></span>
            </Link>
            <Link to={url + '?outcome=NO'} className={button + 'bg-ink text-no'}>
              <span className="truncate">{market.noLabel}</span> <span className="tabular-nums"><Live value={prices.no}>{formatPrice(prices.no)}</Live></span>
            </Link>
          </div>
        </div>
        <Trend marketId={market.id} now={value} />
      </div>
    </section>
  )
}
