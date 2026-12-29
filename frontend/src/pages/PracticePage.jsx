import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { Empty, ErrorNote, Loading, Pager } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { formatChance, formatDate, formatPrice, formatQuantity } from '../lib/format.js'

export default function PracticePage() {
  const [page, setPage] = useState(0)
  const markets = useQuery({
    queryKey: ['practice', 'markets', page],
    queryFn: ({ signal }) => api.get('/practice/markets' + query({ page, size: 24 }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 10_000,
  })
  return (
    <>
      <h1 className="text-xl font-bold">Practice exchange</h1>
      <p className="text-muted mt-1 mb-6 max-w-3xl text-sm">
        Here you trade with other users instead of against real quotes. Place limit orders in copies of real markets. They pay
        out with the real result. You have a separate balance of 10,000 practice credits, which does not count for the leaderboard.
      </p>
      {markets.isPending && <Loading label="Loading markets" />}
      {markets.isError && <ErrorNote error={markets.error} onRetry={markets.refetch} />}
      {markets.isSuccess && markets.data.items.length === 0 && <Empty>New practice markets are being prepared. Try again in a minute.</Empty>}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {markets.data?.items.map((m) => (
          <article key={m.id} className="bg-panel border-line hover:border-brand/60 relative flex flex-col rounded-xl border p-4 transition">
            <h2 className="text-sm leading-snug font-semibold">
              <Link to={'/practice/' + m.id} className="after:absolute after:inset-0">{m.title}</Link>
            </h2>
            <dl className="mt-auto grid grid-cols-3 gap-2 pt-4 text-sm">
              <div><dt className="text-muted text-xs">Best bid</dt><dd className="font-semibold">{formatPrice(m.bestBid)}</dd></div>
              <div><dt className="text-muted text-xs">Best ask</dt><dd className="font-semibold">{formatPrice(m.bestAsk)}</dd></div>
              <div><dt className="text-muted text-xs">Real chance</dt><dd className="font-semibold">{formatChance((m.realYesBid + m.realYesAsk) / 2)}</dd></div>
            </dl>
            <p className="text-muted mt-3 text-xs">{formatQuantity(m.openPairs)} pairs open · closes {formatDate(m.closesAt)}</p>
          </article>
        ))}
      </div>
      {markets.isSuccess && <Pager page={page} totalPages={markets.data.totalPages} onPage={setPage} />}
    </>
  )
}
