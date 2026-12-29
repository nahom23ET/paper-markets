import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import MarketImage from '../components/MarketImage.jsx'
import { Empty, ErrorNote, Loading, PageTitle, Pager } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { chance, formatChance, formatDate, formatPrice, formatQuantity } from '../lib/format.js'

/** One line from 0 to 1 with the users' best bid and ask, and a tick at the real price. */
function PriceLine({ bid, ask, real }) {
  const at = (value) => value * 100 + '%'
  return (
    <div aria-hidden="true" className="bg-ink relative h-2.5 rounded-full">
      {bid != null && <span className="bg-yes/70 absolute inset-y-0 left-0 rounded-l-full" style={{ width: at(bid) }} />}
      {ask != null && <span className="bg-no/70 absolute inset-y-0 right-0 rounded-r-full" style={{ left: at(ask) }} />}
      {real != null && <span className="bg-brand ring-panel absolute -inset-y-1 w-1.5 -translate-x-1/2 rounded-full ring-3" style={{ left: at(real) }} />}
    </div>
  )
}

const realChance = (m) => chance({ yesBid: m.realYesBid, yesAsk: m.realYesAsk })

export default function PracticePage() {
  const [params, setParams] = useSearchParams()
  const page = Math.min(Math.max(Math.trunc(Number(params.get('page'))) || 0, 0), 1000)
  const setPage = (next) => setParams(next ? { page: next } : {})
  const markets = useQuery({
    queryKey: ['practice', 'markets', page],
    queryFn: ({ signal }) => api.get('/practice/markets' + query({ page, size: 24 }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 10_000,
  })
  return (
    <>
      <PageTitle title="Practice exchange">
        Here you trade with other users instead of against real quotes. Place limit orders in copies of real markets. They pay
        out with the real result. Bots keep some orders near the real price, so there is always somebody to trade with. You have a separate balance of 10,000 practice credits, which does not count for the leaderboard.
      </PageTitle>
      <div className="h-8" />
      {markets.isPending && <Loading label="Loading markets" />}
      {markets.isError && <ErrorNote error={markets.error} onRetry={markets.refetch} />}
      {markets.isSuccess && markets.data.items.length === 0 && <Empty>New practice markets are being prepared. Try again in a minute.</Empty>}
      <div className="grid grid-cols-[minmax(0,1fr)] gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {markets.data?.items.map((m) => (
          <article key={m.id} className="bg-panel border-line hover:border-muted/50 relative flex flex-col gap-5 rounded-xl border p-4 transition-colors sm:p-5">
            <div className="flex items-start gap-3">
              <MarketImage market={m} />
              <h2 className="line-clamp-3 min-w-0 text-[15px] leading-snug font-semibold">
                <Link to={'/practice/' + m.id} className="after:absolute after:inset-0">{m.title}</Link>
              </h2>
            </div>
            <div className="mt-auto"><PriceLine bid={m.bestBid} ask={m.bestAsk} real={realChance(m)} /></div>
            <dl className="grid grid-cols-3 gap-2 text-sm">
              <div><dt className="text-muted text-[13px]">Best bid</dt><dd className="text-yes text-lg font-semibold tabular-nums">{formatPrice(m.bestBid)}</dd></div>
              <div><dt className="text-muted text-[13px]">Best ask</dt><dd className="text-no text-lg font-semibold tabular-nums">{formatPrice(m.bestAsk)}</dd></div>
              <div className="text-right"><dt className="text-muted text-[13px]">Real chance</dt><dd className="text-brand text-lg font-semibold tabular-nums">{formatChance(realChance(m))}</dd></div>
            </dl>
            <p className="text-muted text-[13px]">{formatQuantity(m.openPairs)} pairs open · closes {formatDate(m.closesAt)}</p>
          </article>
        ))}
      </div>
      {markets.isSuccess && <Pager page={page} totalPages={markets.data.totalPages} onPage={setPage} />}
    </>
  )
}
