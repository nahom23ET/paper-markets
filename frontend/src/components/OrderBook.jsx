import { bookFor } from '../lib/book.js'
import { formatPrice, formatQuantity } from '../lib/format.js'
import { Empty } from './ui.jsx'

const DEPTH = 6

function Rows({ levels, largest, bar, text, name }) {
  return levels.map(({ price, size, bots }) => (
    <tr key={price} data-testid={name}>
      <td className="relative py-1.5 pl-2 font-semibold">
        <span aria-hidden="true" className={'absolute inset-y-px -right-[200%] rounded-l-md ' + bar} style={{ width: (size / largest) * 300 + '%' }} />
        <span className={'relative ' + text}>{formatPrice(price)}</span>
        {bots && <span className="bg-raised text-muted relative ml-2 rounded-md px-1.5 py-0.5 text-[11px] font-semibold">bot</span>}
      </td>
      <td className="relative py-1.5 text-right">{formatQuantity(size)}</td>
      <td className="relative py-1.5 pr-2 text-right">{formatQuantity(price * size)}</td>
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
      <thead className="text-muted text-[13px]">
        <tr>
          <th className="pb-2 pl-2 text-left font-medium">Price</th>
          <th className="pb-2 text-right font-medium">Shares</th>
          <th className="pr-2 pb-2 text-right font-medium">Total</th>
        </tr>
      </thead>
      <tbody><Rows levels={asks} largest={largest} bar="bg-no/15" text="text-no" name="ask" /></tbody>
      <tbody>
        <tr className="text-muted text-[13px]">
          <td colSpan={3} className="py-2.5 pl-2 font-semibold">
            {spread == null ? 'Only one side has orders' : 'Spread ' + formatPrice(spread)}
          </td>
        </tr>
      </tbody>
      <tbody><Rows levels={bids} largest={largest} bar="bg-yes/15" text="text-yes" name="bid" /></tbody>
    </table>
  )
}
