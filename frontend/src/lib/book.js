import { roundPrice } from './format.js'

const mirror = (level) => ({ ...level, price: roundPrice(1 - level.price) })

/** The same book seen from one outcome. A Yes bid at 0.40 is a No ask at 0.60. */
export function bookFor(book, outcome) {
  if (outcome === 'YES') return { bids: book.bids, asks: book.asks }
  return { bids: book.asks.map(mirror), asks: book.bids.map(mirror) }
}

/** The one level a market trade fills against. */
export function bestLevel(book, outcome, side) {
  if (!book) return null
  const { bids, asks } = bookFor(book, outcome)
  return (side === 'BUY' ? asks : bids)[0] ?? null
}
