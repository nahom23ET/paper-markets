import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import DemoButton from '../components/DemoButton.jsx'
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

const SORTS = [['VOLUME', 'Most traded today'], ['CLOSING', 'Closing soon'], ['NEWEST', 'Newest']]

/** Anybody can type an address, so unknown values fall back to the default. */
const known = (options, value, fallback = '') => (options.some(([v]) => v === value) ? value : fallback)

export default function MarketsPage() {
  // Filters live in the URL, so a search can be shared and the back button works.
  const [params, setParams] = useSearchParams()
  const filters = {
    q: params.get('q') ?? '',
    category: known(CATEGORIES, params.get('category')),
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
          <div className="flex flex-wrap gap-3 max-sm:w-full max-sm:*:flex-1">
            <Link to="/signup" className="bg-text text-ink hover:bg-brand grid min-h-11 place-items-center rounded-xl px-5 text-center font-bold transition-colors">
              Create an account
            </Link>
            <DemoButton />
          </div>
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
