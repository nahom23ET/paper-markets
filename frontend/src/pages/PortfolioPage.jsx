import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { lazy, Suspense, useState } from 'react'
import { Link } from 'react-router'
import { Table, Td, Th } from '../components/Table.jsx'
import { Empty, ErrorNote, Loading, PageTitle, Pager, Panel, Stat } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { useMe } from '../lib/auth.js'
import { formatCredits, formatDateTime, formatPrice, formatQuantity, formatSigned, profitClass } from '../lib/format.js'

const AccountChart = lazy(() => import('../components/AccountChart.jsx'))

const SIZE = 20

function usePaged(name, page) {
  return useQuery({
    queryKey: ['mine', name, 'page', page],
    queryFn: ({ signal }) => api.get(`/portfolio/${name}` + query({ page, size: SIZE }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 30_000,
  })
}

/** Loading, error and empty states around a paged table. */
function PagedPanel({ title, result, empty, page, onPage, children }) {
  return (
    <Panel title={title}>
      {result.isPending && <Loading />}
      {result.isError && <ErrorNote error={result.error} onRetry={result.refetch} />}
      {result.isSuccess && (result.data.items.length === 0 ? <Empty>{empty}</Empty> : children(result.data.items))}
      {result.isSuccess && <Pager page={page} totalPages={result.data.totalPages} onPage={onPage} />}
    </Panel>
  )
}

const MarketLink = ({ item }) => (
  <Link to={`/markets/${item.marketId}?outcome=${item.outcome}`} className="line-clamp-2 min-w-48 font-medium hover:underline">
    {item.title}
  </Link>
)

function Positions() {
  const [page, setPage] = useState(0)
  const result = usePaged('positions', page)
  return (
    <PagedPanel title="Open positions" result={result} page={page} onPage={setPage}
      empty="You have no open positions. Pick a market to start.">
      {(items) => (
        <Table label="Open positions">
          <thead>
            <tr><Th>Market</Th><Th>Side</Th><Th right>Shares</Th><Th right>Avg. price</Th><Th right>Price now</Th><Th right>Value</Th><Th right>Profit</Th></tr>
          </thead>
          <tbody>
            {items.map((p) => (
              <tr key={p.marketId + p.outcome}>
                <Td><MarketLink item={p} /></Td>
                <Td><span className={p.outcome === 'YES' ? 'text-yes' : 'text-no'}>{p.outcomeLabel}</span></Td>
                <Td right>{formatQuantity(p.quantity)}</Td>
                <Td right>{formatPrice(p.averagePrice)}</Td>
                <Td right>{formatPrice(p.markPrice)}</Td>
                <Td right>{formatCredits(p.value)}</Td>
                <Td right><span className={profitClass(p.unrealizedPnl)}>{formatSigned(p.unrealizedPnl)}</span></Td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </PagedPanel>
  )
}

function Payouts() {
  const [page, setPage] = useState(0)
  const result = usePaged('payouts', page)
  return (
    <PagedPanel title="Settled markets" result={result} page={page} onPage={setPage}
      empty="Markets you hold until the result is known appear here.">
      {(items) => (
        <Table label="Settled markets">
          <thead>
            <tr><Th>Time</Th><Th>Market</Th><Th>Side</Th><Th right>Shares</Th><Th right>Cost</Th><Th right>Paid out</Th><Th right>Profit</Th></tr>
          </thead>
          <tbody>
            {items.map((p) => (
              <tr key={p.marketId + p.outcome}>
                <Td><span className="text-muted whitespace-nowrap">{formatDateTime(p.createdAt)}</span></Td>
                <Td><MarketLink item={p} /></Td>
                <Td><span className={p.outcome === 'YES' ? 'text-yes' : 'text-no'}>{p.outcomeLabel}</span></Td>
                <Td right>{formatQuantity(p.quantity)}</Td>
                <Td right>{formatCredits(p.cost)}</Td>
                <Td right>{formatCredits(p.amount)}</Td>
                <Td right><span className={profitClass(p.realizedPnl)}>{formatSigned(p.realizedPnl)}</span></Td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </PagedPanel>
  )
}

function History() {
  const [page, setPage] = useState(0)
  const result = usePaged('trades', page)
  return (
    <PagedPanel title="Trade history" result={result} page={page} onPage={setPage} empty="You have not traded yet.">
      {(items) => (
        <Table label="Trade history">
          <thead>
            <tr><Th>Time</Th><Th>Market</Th><Th>Trade</Th><Th right>Shares</Th><Th right>Price</Th><Th right>Credits</Th><Th right>Profit</Th></tr>
          </thead>
          <tbody>
            {items.map((t) => (
              <tr key={t.id}>
                <Td><span className="text-muted whitespace-nowrap">{formatDateTime(t.createdAt)}</span></Td>
                <Td><MarketLink item={t} /></Td>
                <Td>{t.side === 'BUY' ? 'Buy' : 'Sell'} <span className={t.outcome === 'YES' ? 'text-yes' : 'text-no'}>{t.outcomeLabel}</span></Td>
                <Td right>{formatQuantity(t.quantity)}</Td>
                <Td right>{formatPrice(t.price)}</Td>
                <Td right>{formatSigned(t.side === 'BUY' ? -t.amount : t.amount)}</Td>
                <Td right><span className={profitClass(t.realizedPnl)}>{formatSigned(t.realizedPnl)}</span></Td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </PagedPanel>
  )
}

export default function PortfolioPage() {
  const summary = useQuery({
    queryKey: ['mine', 'summary'],
    queryFn: ({ signal }) => api.get('/portfolio', { signal }),
    refetchInterval: 30_000,
  })
  const history = useQuery({
    queryKey: ['mine', 'history'],
    queryFn: ({ signal }) => api.get('/portfolio/history', { signal }),
    refetchInterval: 60_000,
  })
  const me = useMe()
  const s = summary.data
  return (
    <div className="space-y-6">
      <PageTitle title="Portfolio" />
      {me.data?.demo && (
        <p className="border-brand/50 rounded-2xl border p-4 text-[15px] leading-relaxed">
          <strong>This is your own demo account.</strong> Its past is made up of example trades we picked, in real markets at real
          past prices. Everything you trade from now on uses live prices. The account is gone when you log out.{' '}
          <Link to="/" className="text-brand font-semibold">Find a market to trade</Link>
        </p>
      )}
      {summary.isError && <ErrorNote error={summary.error} onRetry={summary.refetch} />}
      {s && (
        <dl className="grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
          <div className="bg-brand text-ink col-span-2 rounded-2xl p-5 sm:p-6">
            <dt className="font-semibold">Account value</dt>
            <dd className="mt-1 text-5xl leading-none font-extrabold tracking-tighter tabular-nums sm:text-6xl">{formatCredits(s.equity)}</dd>
            <dd className="mt-6">
              <div aria-hidden="true" className="bg-ink/20 h-2.5 overflow-hidden rounded-full">
                <div className="bg-ink h-full" style={{ width: (s.equity > 0 ? (s.cash / s.equity) * 100 : 0) + '%' }} />
              </div>
              <div className="mt-2 flex justify-between text-sm font-semibold tabular-nums">
                <span>Cash {formatCredits(s.cash)}</span>
                <span>In positions {formatCredits(s.equity - s.cash)}</span>
              </div>
            </dd>
          </div>
          <Stat label="Open profit" value={formatSigned(s.unrealizedPnl)} tone={profitClass(s.unrealizedPnl)} />
          <Stat label="Realized profit" value={formatSigned(s.realizedPnl)} tone={profitClass(s.realizedPnl)} />
        </dl>
      )}
      <Panel title="Account value over time">
        {history.isPending && <Loading />}
        {history.isError && <ErrorNote error={history.error} onRetry={history.refetch} />}
        {history.data && <Suspense fallback={<Loading />}><AccountChart points={history.data} /></Suspense>}
        {history.data && <p className="text-muted mt-3 text-[13px]">The dashed line is the 10,000 credits you started with. Saved every 15 minutes while the app is in use.</p>}
      </Panel>
      <Positions />
      <Payouts />
      <History />
    </div>
  )
}
