import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import Featured from '../components/Featured.jsx'
import { Icon } from '../components/icons.jsx'
import MarketCard from '../components/MarketCard.jsx'
import { Empty, ErrorNote, Loading, Pager } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { useMe } from '../lib/auth.js'
import { chance } from '../lib/format.js'
import { CATEGORIES, SOURCES } from '../lib/markets.js'
import { useLivePrices } from '../lib/useLivePrices.js'

/** The busiest market that is still undecided. A short list needs no headline. */
function pickFeatured(items) {
  if (items.length < 6) return undefined
  return items.find((m) => chance(m) >= 0.15 && chance(m) <= 0.85)
}

export default function MarketsPage() {
  // Filters live in the URL, so a search can be shared and the back button works.
  const [params, setParams] = useSearchParams()
  const filters = {
    q: params.get('q') ?? '',
    category: params.get('category') ?? '',
    source: params.get('source') ?? '',
    sort: params.get('sort') ?? 'VOLUME',
    page: Number(params.get('page') ?? 0) || 0,
  }
  const update = (changes) => {
    const next = { ...filters, page: 0, ...changes }
    setParams(query({ ...next, page: next.page || '', sort: next.sort === 'VOLUME' ? '' : next.sort }))
  }

  const [text, setText] = useState(filters.q)
  useEffect(() => {
    if (text === filters.q) return undefined
    const timer = setTimeout(() => update({ q: text }), 300)
    return () => clearTimeout(timer)
    // Only typing starts a search. Other filter changes must not restart the timer.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [text])

  const markets = useQuery({
    queryKey: ['markets', filters],
    queryFn: ({ signal }) => api.get('/markets' + query({ ...filters, size: 24 }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 60_000,
  })
  const items = markets.data?.items ?? []
  const quotes = useLivePrices(items.map((m) => m.id))
  const me = useMe()
  const front = !filters.q && !filters.category && !filters.source && filters.sort === 'VOLUME' && filters.page === 0
  const featured = front ? pickFeatured(items) : undefined

  return (
    <>
      <h1 className="sr-only">Markets</h1>
      {featured && <Featured key={featured.id} market={featured} quote={quotes[featured.id]} />}
      {featured && me.isSuccess && !me.data && (
        <div className="mb-8 flex flex-wrap items-center justify-between gap-x-8 gap-y-4">
          <p className="max-w-2xl text-lg leading-snug font-medium">
            Trade real Polymarket and Kalshi questions with 10,000 simulated credits, and find out how good your forecasts are.
          </p>
          <Link to="/signup" className="bg-text text-ink hover:bg-brand grid min-h-11 place-items-center rounded-xl px-5 font-bold transition-colors">
            Start with 10,000 credits
          </Link>
        </div>
      )}
      <div className="-mx-4 mb-4 flex gap-1.5 overflow-x-auto px-4 py-1 [scrollbar-width:none]" role="group" aria-label="Category">
        {CATEGORIES.map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={filters.category === value}
            onClick={() => update({ category: value })}
            className={
              'flex min-h-10 items-center gap-2 rounded-full px-4 text-sm font-semibold whitespace-nowrap transition-colors ' +
              (filters.category === value ? 'bg-brand text-ink' : 'bg-panel text-muted hover:text-text')
            }
          >
            {value && <Icon name={value} className="size-4" />}
            {label}
          </button>
        ))}
      </div>
      <div className="mb-6 flex flex-wrap gap-3">
        <div className="relative min-w-60 flex-1">
          <Icon name="search" className="text-muted pointer-events-none absolute top-3 left-3.5 size-5" />
          <input
          type="search"
          value={text}
          maxLength={100}
          onChange={(e) => setText(e.target.value)}
          placeholder="Search markets"
          aria-label="Search markets"
          className="field w-full pl-11!"
        />
        </div>
        <select aria-label="Exchange" value={filters.source} onChange={(e) => update({ source: e.target.value })} className="field max-sm:flex-1">
          <option value="">Both exchanges</option>
          {Object.entries(SOURCES).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <select aria-label="Sort by" value={filters.sort} onChange={(e) => update({ sort: e.target.value })} className="field max-sm:flex-1">
          <option value="VOLUME">Most traded today</option>
          <option value="CLOSING">Closing soon</option>
          <option value="NEWEST">Newest</option>
        </select>
      </div>

      {markets.isPending && <Loading label="Loading markets" />}
      {markets.isError && <ErrorNote error={markets.error} onRetry={markets.refetch} />}
      {markets.isSuccess && items.length === 0 && <Empty>No open markets match this search.</Empty>}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {items.filter((market) => market !== featured).map((market) => (
          <MarketCard key={market.id} market={market} quote={quotes[market.id]} />
        ))}
      </div>
      {markets.isSuccess && (
        <Pager page={filters.page} totalPages={markets.data.totalPages} onPage={(page) => update({ page })} />
      )}
    </>
  )
}
