import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import MarketCard from '../components/MarketCard.jsx'
import { Empty, ErrorNote, Loading, Pager } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { CATEGORIES, SOURCES } from '../lib/markets.js'
import { useLivePrices } from '../lib/useLivePrices.js'

const field = 'bg-panel border-line rounded-lg border px-3 py-2 text-sm'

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

  return (
    <>
      <h1 className="sr-only">Markets</h1>
      <div className="mb-4 flex gap-1 overflow-x-auto pb-1" role="group" aria-label="Category">
        {CATEGORIES.map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={filters.category === value}
            onClick={() => update({ category: value })}
            className={
              'rounded-full px-3 py-1.5 text-sm font-medium whitespace-nowrap ' +
              (filters.category === value ? 'bg-text text-ink' : 'text-muted hover:text-text')
            }
          >
            {label}
          </button>
        ))}
      </div>
      <div className="mb-6 flex flex-wrap gap-3">
        <input
          type="search"
          value={text}
          maxLength={100}
          onChange={(e) => setText(e.target.value)}
          placeholder="Search markets"
          aria-label="Search markets"
          className={field + ' min-w-60 flex-1'}
        />
        <select aria-label="Exchange" value={filters.source} onChange={(e) => update({ source: e.target.value })} className={field}>
          <option value="">Both exchanges</option>
          {Object.entries(SOURCES).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <select aria-label="Sort by" value={filters.sort} onChange={(e) => update({ sort: e.target.value })} className={field}>
          <option value="VOLUME">Most traded today</option>
          <option value="CLOSING">Closing soon</option>
          <option value="NEWEST">Newest</option>
        </select>
      </div>

      {markets.isPending && <Loading label="Loading markets" />}
      {markets.isError && <ErrorNote error={markets.error} onRetry={markets.refetch} />}
      {markets.isSuccess && items.length === 0 && <Empty>No open markets match this search.</Empty>}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {items.map((market) => (
          <MarketCard key={market.id} market={market} quote={quotes[market.id]} />
        ))}
      </div>
      {markets.isSuccess && (
        <Pager page={filters.page} totalPages={markets.data.totalPages} onPage={(page) => update({ page })} />
      )}
    </>
  )
}
