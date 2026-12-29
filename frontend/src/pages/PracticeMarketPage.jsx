import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams, useSearchParams } from 'react-router'
import MarketImage from '../components/MarketImage.jsx'
import OrderBook from '../components/OrderBook.jsx'
import OrderTicket from '../components/OrderTicket.jsx'
import { Table, Td, Th } from '../components/Table.jsx'
import { Empty, ErrorNote, Loading, Panel } from '../components/ui.jsx'
import { api } from '../lib/api.js'
import { useMe, useRefreshMine } from '../lib/auth.js'
import { formatChance, formatDate, formatDateTime, formatPrice, formatQuantity } from '../lib/format.js'

const STATUS = { OPEN: 'Open', FILLED: 'Filled', CANCELLED: 'Cancelled' }
const KIND = { MINT: 'New pair', TRANSFER: 'Shares sold', BURN: 'Pair handed back' }

function MyOrders({ marketId, labels, orders, onChanged }) {
  const cancel = useMutation({
    mutationFn: (id) => api.delete('/practice/orders/' + id),
    onSettled: onChanged,
  })
  return (
    <Panel title="My orders here" className="max-lg:order-4">
      {cancel.isError && <div className="mb-3"><ErrorNote error={cancel.error} /></div>}
      {orders.isPending && <Loading />}
      {orders.isError && <ErrorNote error={orders.error} onRetry={orders.refetch} />}
      {orders.isSuccess && orders.data.items.length === 0 && <Empty>You have no orders in this market.</Empty>}
      {orders.data?.items.length > 0 && (
        <Table label="My orders here">
          <thead><tr><Th>Order</Th><Th right>Price</Th><Th right>Filled</Th><Th>Status</Th><Th /></tr></thead>
          <tbody>
            {orders.data.items.map((o) => (
              <tr key={marketId + '-' + o.id}>
                <Td>{o.side === 'BUY' ? 'Buy' : 'Sell'} <span className={o.outcome === 'YES' ? 'text-yes' : 'text-no'}>{labels[o.outcome]}</span></Td>
                <Td right>{formatPrice(o.price)}</Td>
                <Td right>{formatQuantity(o.filled)} / {formatQuantity(o.quantity)}</Td>
                <Td>{STATUS[o.status]}</Td>
                <Td right>
                  {o.status === 'OPEN' && (
                    <button type="button" disabled={cancel.isPending} onClick={() => cancel.mutate(o.id)}
                      aria-label={`Cancel order ${o.id}`} className="text-no font-semibold hover:underline">
                      Cancel
                    </button>
                  )}
                </Td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
    </Panel>
  )
}

export default function PracticeMarketPage() {
  const { id } = useParams()
  const [params, setParams] = useSearchParams()
  const outcome = params.get('outcome') === 'NO' ? 'NO' : 'YES'
  const me = useMe()
  const client = useQueryClient()
  const refreshMine = useRefreshMine()
  const loggedIn = Boolean(me.data)

  const detail = useQuery({
    queryKey: ['practice', 'market', id],
    queryFn: ({ signal }) => api.get('/practice/markets/' + id, { signal }),
    refetchInterval: 2_000,
  })
  const orders = useQuery({
    queryKey: ['mine', 'practice-orders', id],
    queryFn: ({ signal }) => api.get('/practice/orders?practiceMarketId=' + id, { signal }),
    enabled: loggedIn,
    refetchInterval: 5_000,
  })
  const positions = useQuery({
    queryKey: ['mine', 'practice-positions', id],
    queryFn: ({ signal }) => api.get('/practice/positions?practiceMarketId=' + id, { signal }),
    enabled: loggedIn,
    refetchInterval: 5_000,
  })

  if (detail.isPending) return <Loading label="Loading market" />
  if (detail.isError) return <ErrorNote error={detail.error} onRetry={detail.refetch} back={['/practice', 'Back to the practice exchange']} />

  const { market, bids, asks, recentFills } = detail.data
  const labels = { YES: market.yesLabel, NO: market.noLabel }
  const held = positions.data?.items ?? []
  const free = Object.fromEntries(held.map((p) => [p.outcome, p.quantity - p.reserved]))
  const refresh = () => Promise.all([refreshMine(), client.invalidateQueries({ queryKey: ['practice'] })])

  return (
    <div className="grid grid-cols-[minmax(0,1fr)] items-start gap-6 lg:grid-cols-[minmax(0,1fr)_21.5rem]">
      <div className="max-lg:contents lg:space-y-6">
        <header className="max-lg:order-1">
          <Link to="/practice" className="text-brand text-sm font-semibold">Practice exchange</Link>
          <div className="mt-3 flex items-center gap-4">
            <MarketImage market={market} className="size-14 rounded-2xl sm:size-16" />
            <h1 className="min-w-0 text-2xl leading-[1.12] font-extrabold tracking-tight sm:text-4xl">{market.title}</h1>
          </div>
          <p className="text-muted mt-3 text-sm">
            {formatQuantity(market.openPairs)} pairs open · closes {formatDate(market.closesAt)} ·{' '}
            <Link to={'/markets/' + market.marketId} className="text-brand font-semibold">real market</Link>
            {market.realYesBid != null && market.realYesAsk != null && <> at {formatChance((market.realYesBid + market.realYesAsk) / 2)}</>}
          </p>
          {market.status === 'CLOSED' && <p className="mt-1 text-sm font-semibold">Closed, waiting for the real result</p>}
          {market.status === 'SETTLED' && <p className="mt-1 text-sm font-semibold">Settled: {market.yesLabel} paid {market.yesPayout}, {market.noLabel} paid {1 - market.yesPayout}</p>}
        </header>
        <Panel title={`Order book: ${labels[outcome]}`} className="max-lg:order-3">
          <OrderBook book={{ bids, asks }} outcome={outcome} />
          {[...bids, ...asks].some((l) => l.bots) && (
            <p className="text-muted mt-3 text-[13px]">Prices marked “bot” come only from practice bots, which follow the real market.</p>
          )}
        </Panel>
        {loggedIn && held.length > 0 && (
          <Panel title="My shares" className="max-lg:order-4">
            <Table label="My shares">
              <thead><tr><Th>Side</Th><Th right>Shares</Th><Th right>In sell orders</Th><Th right>Avg. price</Th></tr></thead>
              <tbody>
                {held.map((p) => (
                  <tr key={p.outcome}>
                    <Td><span className={p.outcome === 'YES' ? 'text-yes' : 'text-no'}>{p.outcomeLabel}</span></Td>
                    <Td right>{formatQuantity(p.quantity)}</Td>
                    <Td right>{formatQuantity(p.reserved)}</Td>
                    <Td right>{formatPrice(p.averagePrice)}</Td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </Panel>
        )}
        {loggedIn && <MyOrders marketId={id} labels={labels} orders={orders} onChanged={refresh} />}
        <Panel title="Recent trades" className="max-lg:order-5">
          {recentFills.length === 0 ? <Empty>No trades yet. Place the first order.</Empty> : (
            <Table label="Recent trades">
              <thead><tr><Th>Time</Th><Th>What happened</Th><Th right>Shares</Th><Th right>Price of {market.yesLabel}</Th></tr></thead>
              <tbody>
                {recentFills.map((f, i) => (
                  <tr key={f.createdAt + i}>
                    <Td>{formatDateTime(f.createdAt)}</Td>
                    <Td>{KIND[f.kind]}</Td>
                    <Td right>{formatQuantity(f.quantity)}</Td>
                    <Td right>{formatPrice(f.yesPrice)}</Td>
                  </tr>
                ))}
              </tbody>
            </Table>
          )}
        </Panel>
      </div>
      <div className="max-lg:order-2 lg:sticky lg:top-20">
        <OrderTicket market={market} book={{ bids, asks }} outcome={outcome} free={free} onPlaced={refresh}
          onOutcome={(value) => setParams({ outcome: value }, { replace: true })} />
      </div>
    </div>
  )
}
