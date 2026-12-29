import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { Table, Td, Th } from '../components/Table.jsx'
import { Empty, ErrorNote, Loading, Pager, Panel, Stat } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { formatCredits, formatDateTime, formatPrice, formatQuantity, formatSigned, profitClass } from '../lib/format.js'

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
  const s = summary.data
  return (
    <div className="space-y-6">
      <h1 className="text-xl font-bold">Portfolio</h1>
      {summary.isError && <ErrorNote error={summary.error} onRetry={summary.refetch} />}
      {s && (
        <dl className="grid grid-cols-2 gap-4 lg:grid-cols-4">
          <Stat label="Account value" value={formatCredits(s.equity)} />
          <Stat label="Cash" value={formatCredits(s.cash)} />
          <Stat label="Open profit" value={formatSigned(s.unrealizedPnl)} tone={profitClass(s.unrealizedPnl)} />
          <Stat label="Realized profit" value={formatSigned(s.realizedPnl)} tone={profitClass(s.realizedPnl)} />
        </dl>
      )}
      <Positions />
      <Payouts />
      <History />
    </div>
  )
}
