import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import DemoButton from '../components/DemoButton.jsx'
import HotPicks from '../components/HotPicks.jsx'
import { Icon } from '../components/icons.jsx'
import MarketCard from '../components/MarketCard.jsx'
import SportFilter from '../components/SportFilter.jsx'
import { Empty, ErrorNote, Loading, Pager } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { useMe } from '../lib/auth.js'
import { CATEGORIES, SOURCES, SPORTS } from '../lib/markets.js'
import { useLivePrices } from '../lib/useLivePrices.js'

const SORTS = [['VOLUME', 'Most traded today'], ['CLOSING', 'Closing soon'], ['NEWEST', 'Newest']]

/** Anybody can type an address, so unknown values fall back to the default. */
const known = (options, value, fallback = '') => (options.some(([v]) => v === value) ? value : fallback)

export default function MarketsPage() {
  // Filters live in the URL, so a search can be shared and the back button works.
  const [params, setParams] = useSearchParams()
  const filters = {
    q: params.get('q') ?? '',
    category: known(CATEGORIES, params.get('category')),
    sport: params.get('category') === 'SPORTS' ? known(Object.entries(SPORTS), params.get('sport')) : '',
    source: known(Object.entries(SOURCES), params.get('source')),
    sort: known(SORTS, params.get('sort'), 'VOLUME'),
    page: Math.min(Math.max(Math.trunc(Number(params.get('page'))) || 0, 0), 1000),
  }
  const [text, setText] = useState(filters.q)
  const [typing, setTyping] = useState(false)
  const [urlText, setUrlText] = useState(filters.q)
  if (urlText !== filters.q) {
    // The address changed: by our own search below, or by the back button or the logo.
    setUrlText(filters.q)
    if (text.trim() !== filters.q && !typing) setText(filters.q)
  }
  const update = (changes, options) => {
    // The text goes along, so a click right after typing does not lose it.
    const next = { ...filters, q: text.trim(), page: 0, ...changes }
    setParams(query({ ...next, page: next.page || '', sort: next.sort === 'VOLUME' ? '' : next.sort }), options)
  }
  useEffect(() => {
    if (!typing) return undefined
    const timer = setTimeout(() => {
      setTyping(false)
      if (text.trim() !== filters.q) update()
    }, 300)
    return () => clearTimeout(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [text, typing, params])

  const markets = useQuery({
    queryKey: ['markets', filters],
    queryFn: ({ signal }) => api.get('/markets' + query({ ...filters, size: 24 }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 60_000,
  })
  const items = markets.data?.items ?? []
  const lastPage = Math.max((markets.data?.totalPages ?? 1) - 1, 0)
  const pastTheEnd = markets.isSuccess && !markets.isPlaceholderData && filters.page > lastPage
  useEffect(() => {
    if (pastTheEnd) update({ page: lastPage }, { replace: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pastTheEnd, lastPage])
  const me = useMe()
  const front = !filters.q && !filters.category && !filters.source && filters.sort === 'VOLUME' && filters.page === 0
  const hotQuery = useQuery({
    queryKey: ['markets', 'hot'],
    queryFn: ({ signal }) => api.get('/markets/hot', { signal }),
    refetchInterval: 60_000,
    enabled: front,
  })
  // One or two questions are no selection.
  // It waits for the account, so the invitation above it does not push it down.
  const hot = front && !me.isPending && hotQuery.data?.length >= 3 ? hotQuery.data : []
  const hotIds = new Set(hot.map((m) => m.id))
  const quotes = useLivePrices([...new Set([...hotIds, ...items.map((m) => m.id)])])

  return (
    <>
      <h1 className="sr-only">Markets</h1>
      <div className="border-line -mx-4 -mt-6 mb-6 flex gap-6 overflow-x-auto border-b px-4 sm:mx-0 sm:px-0 [scrollbar-width:none]" role="group" aria-label="Category">
        {CATEGORIES.map(([value, label]) => (
          <button
            key={value}
            type="button"
            aria-pressed={filters.category === value}
            onClick={() => update({ category: value, sport: '' })}
            className={
              'min-h-12 border-b-2 text-[15px] font-medium whitespace-nowrap transition-colors ' +
              (filters.category === value ? 'border-brand text-text' : 'text-muted hover:text-text border-transparent')
            }
          >
            {label}
          </button>
        ))}
      </div>
      {front && me.isSuccess && !me.data && (
        <section aria-label="Try it" className="border-line bg-panel mb-8 flex flex-wrap items-center justify-between gap-x-8 gap-y-4 rounded-xl border p-4 sm:px-6">
          <p className="max-w-2xl leading-snug font-medium sm:text-lg">
            Trade real Polymarket and Kalshi questions with 10,000 simulated credits, and find out how good your forecasts are.
          </p>
          <div className="flex flex-wrap gap-3 max-sm:w-full max-sm:*:flex-1">
            <DemoButton solid />
            <Link to="/signup" className="border-line hover:border-muted grid min-h-11 place-items-center rounded-xl border px-5 text-center font-semibold whitespace-nowrap transition-colors">
              Create an account
            </Link>
          </div>
        </section>
      )}
      {filters.category === 'SPORTS' && <SportFilter value={filters.sport} onChange={(sport) => update({ sport })} />}
      {hot.length > 0 && <HotPicks markets={hot} quotes={quotes} />}
      <div className="mb-5 flex flex-wrap items-center gap-3">
        {front && <h2 className="mr-3 text-2xl font-semibold">All markets</h2>}
        <div className="relative min-w-60 flex-1">
          <Icon name="search" className="text-muted pointer-events-none absolute top-3 left-3.5 size-5" />
          <input
            type="search"
            value={text}
            maxLength={100}
            onChange={(e) => {
              setText(e.target.value)
              setTyping(true)
            }}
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
          {SORTS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </div>

      {markets.isPending && <Loading label="Loading markets" />}
      {markets.isError && <ErrorNote error={markets.error} onRetry={markets.refetch} />}
      {markets.isSuccess && items.length === 0 && <Empty>No open markets match this search.</Empty>}
      <div className="grid grid-cols-[minmax(0,1fr)] gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {items.filter((market) => !hotIds.has(market.id)).map((market) => (
          <MarketCard key={market.id} market={market} quote={quotes[market.id]} />
        ))}
      </div>
      {markets.isSuccess && (
        <Pager page={filters.page} totalPages={markets.data.totalPages} onPage={(page) => update({ page })} />
      )}
    </>
  )
}
