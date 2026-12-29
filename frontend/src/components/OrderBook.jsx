import { bookFor } from '../lib/book.js'
import { formatPrice, formatQuantity } from '../lib/format.js'
import { Empty } from './ui.jsx'

const DEPTH = 6

function Rows({ levels, largest, bar, name }) {
  return levels.map(({ price, size }) => (
    <tr key={price} data-testid={name}>
      <td className="relative py-1 pl-2">
        <span aria-hidden="true" className={'absolute inset-y-0.5 left-0 rounded-r ' + bar} style={{ width: (size / largest) * 100 + '%' }} />
        <span className="relative">{formatPrice(price)}</span>
      </td>
      <td className="py-1 text-right">{formatQuantity(size)}</td>
      <td className="py-1 text-right">{formatQuantity(price * size)}</td>
    </tr>
  ))
}

/** Asks on top with the best one lowest, bids below, so the spread sits in the middle. */
export default function OrderBook({ book, outcome }) {
  const view = bookFor(book, outcome)
  const asks = view.asks.slice(0, DEPTH).reverse()
  const bids = view.bids.slice(0, DEPTH)
  if (!asks.length && !bids.length) return <Empty>The order book is empty.</Empty>
  const largest = Math.max(...asks.map((l) => l.size), ...bids.map((l) => l.size))
  const spread = asks.length && bids.length ? asks.at(-1).price - bids[0].price : null
  return (
    <table className="w-full table-fixed text-sm tabular-nums">
      <thead className="text-muted text-xs">
        <tr>
          <th className="pb-2 pl-2 text-left font-medium">Price</th>
          <th className="pb-2 text-right font-medium">Shares</th>
          <th className="pb-2 text-right font-medium">Total</th>
        </tr>
      </thead>
      <tbody><Rows levels={asks} largest={largest} bar="bg-no/25" name="ask" /></tbody>
      <tbody>
        <tr className="border-line text-muted border-y text-xs">
          <td colSpan={3} className="py-1.5 pl-2">
            {spread == null ? 'Only one side has orders' : 'Spread ' + formatPrice(spread)}
          </td>
        </tr>
      </tbody>
      <tbody><Rows levels={bids} largest={largest} bar="bg-yes/25" name="bid" /></tbody>
    </table>
  )
}
