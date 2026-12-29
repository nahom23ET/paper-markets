import { useQuery } from '@tanstack/react-query'
import { lazy, Suspense } from 'react'
import { useParams, useSearchParams } from 'react-router'
import { Live } from '../components/Chance.jsx'
import MarketImage from '../components/MarketImage.jsx'
import OrderBook from '../components/OrderBook.jsx'
import TradeTicket from '../components/TradeTicket.jsx'
import { Empty, ErrorNote, Loading, Panel } from '../components/ui.jsx'
import { api } from '../lib/api.js'
import { useMe } from '../lib/auth.js'
import { chance, formatChance, formatCompact, formatDate } from '../lib/format.js'
import { SOURCES } from '../lib/markets.js'
import { useLivePrices } from '../lib/useLivePrices.js'

// The chart library is large, so it is only loaded on pages that draw something.
const PriceChart = lazy(() => import('../components/PriceChart.jsx'))

const STATUS = { PAUSED: 'Trading is paused', CLOSED: 'Closed, waiting for the result' }

export default function MarketPage() {
  const { id } = useParams()
  const [params, setParams] = useSearchParams()
  const outcome = params.get('outcome') === 'NO' ? 'NO' : 'YES'
  const me = useMe()

  const marketQuery = useQuery({
    queryKey: ['market', id],
    queryFn: ({ signal }) => api.get('/markets/' + id, { signal }),
    refetchInterval: 60_000,
  })
  const market = marketQuery.data
  const open = market?.status === 'OPEN'
  const quote = useLivePrices(open ? [market.id] : [])[market?.id]
  const bookQuery = useQuery({
    queryKey: ['book', id],
    queryFn: ({ signal }) => api.get(`/markets/${id}/book`, { signal }),
    enabled: open,
    refetchInterval: 3_000,
  })
  const positions = useQuery({
    queryKey: ['mine', 'positions', id],
    queryFn: ({ signal }) => api.get('/portfolio/positions?marketId=' + id, { signal }),
    enabled: Boolean(me.data && market),
  })

  if (marketQuery.isPending) return <Loading label="Loading market" />
  if (marketQuery.isError) return <ErrorNote error={marketQuery.error} onRetry={marketQuery.refetch} back={['/', 'Back to markets']} />

  const held = Object.fromEntries((positions.data?.items ?? []).map((p) => [p.outcome, p.quantity]))
  const now = chance({ ...market, ...quote })
  const book = bookQuery.isError ? undefined : bookQuery.data

  return (
    <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-6 lg:grid-cols-[minmax(0,1fr)_21.5rem]">
      {/* On a phone the ticket sits between the chart and the order book. */}
      <div className="max-lg:contents lg:space-y-6">
        <header className="max-lg:order-1 flex flex-wrap items-center gap-x-5 gap-y-4 pb-1">
          <MarketImage market={market} className="size-14 rounded-xl sm:size-16" />
          <div className="min-w-0 flex-1 basis-56">
            <h1 className="text-2xl leading-[1.12] font-semibold tracking-tight sm:text-3xl">{market.title}</h1>
            <p className="text-muted mt-2 text-sm">
              {market.eventTitle && !market.title.includes(market.eventTitle) && market.eventTitle + ' · '}
              {SOURCES[market.source]} · {formatCompact(market.volumeTotal)} traded · closes {formatDate(market.closesAt)}
            </p>
            {STATUS[market.status] && <p className="mt-1 text-sm font-semibold">{STATUS[market.status]}</p>}
            {market.status === 'RESOLVED' && (
              <p className="mt-1 text-sm font-semibold">
                Resolved: {market.yesPayout === 1 ? market.yesLabel : market.yesPayout === 0 ? market.noLabel : `split, ${market.yesLabel} paid ${market.yesPayout}`}
              </p>
            )}
          </div>
          {open && (
            <div className="max-sm:flex max-sm:w-full max-sm:items-baseline max-sm:gap-2 sm:text-right">
              <div className="text-5xl leading-none font-semibold tracking-tight tabular-nums"><Live value={now}>{formatChance(now)}</Live></div>
              <div className="text-muted mt-1 text-sm">chance of {market.yesLabel}</div>
            </div>
          )}
        </header>
        <Panel className="max-lg:order-2">
          <Suspense fallback={<Loading label="Loading chart" />}>
            <PriceChart marketId={market.id} label={market.yesLabel} />
          </Suspense>
        </Panel>
        <Panel className="max-lg:order-4" title={`Order book: ${outcome === 'YES' ? market.yesLabel : market.noLabel}`}
          action={book?.stale && open && <span className="text-muted text-xs">Delayed</span>}>
          {!open ? <Empty>There is no order book because the market is not open.</Empty>
            : bookQuery.isError ? <ErrorNote error={bookQuery.error} onRetry={bookQuery.refetch} />
            : book ? <OrderBook book={book} outcome={outcome} />
            : <Loading label="Loading order book" />}
        </Panel>
        {market.description && (
          <Panel className="max-lg:order-5" title="Rules">
            <p className="text-muted text-sm break-words whitespace-pre-line">{market.description}</p>
            {market.sourceUrl && (
              <a href={market.sourceUrl} target="_blank" rel="noreferrer" className="text-brand mt-3 inline-block text-sm font-semibold">
                View on {SOURCES[market.source]}
              </a>
            )}
          </Panel>
        )}
      </div>
      <div className="max-lg:order-3 lg:sticky lg:top-20">
        <TradeTicket market={market} book={book} outcome={outcome} held={held}
          onOutcome={(value) => setParams({ outcome: value }, { replace: true })} />
      </div>
    </div>
  )
}
