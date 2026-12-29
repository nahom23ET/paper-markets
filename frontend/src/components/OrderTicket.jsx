import { useMutation } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../lib/api.js'
import { bestLevel } from '../lib/book.js'
import { useMe } from '../lib/auth.js'
import { formatCredits, formatPrice, formatQuantity } from '../lib/format.js'
import { Button, Panel } from './ui.jsx'

const toggle = 'flex-1 min-w-0 min-h-11 truncate rounded-xl px-3 py-2 text-sm font-semibold transition-colors '
const field = 'field w-full text-lg! font-semibold tabular-nums'

function describe(order, label) {
  const filled = `${formatQuantity(order.filled)} of ${formatQuantity(order.quantity)} ${label} filled.`
  if (order.cancelReason === 'SELF_TRADE') return filled + ' The rest was cancelled, because it would have traded with your own order.'
  if (order.status === 'FILLED') return filled
  return filled + ' The rest waits in the order book.'
}

export default function OrderTicket({ market, book, outcome, onOutcome, free, onPlaced }) {
  const me = useMe()
  const location = useLocation()
  const [side, setSide] = useState('BUY')
  // Until something is typed, the price follows the best one that would trade right away.
  const [typed, setPrice] = useState(null)
  const price = typed ?? (bestLevel(book, outcome, side)?.price ?? 0.5).toFixed(2)
  const [quantity, setQuantity] = useState('10')
  // The same rule as for real trades: the key changes only when the order does.
  const attempt = useRef(null)

  const labels = { YES: market.yesLabel, NO: market.noLabel }
  const validPrice = /^0?\.\d{1,2}$/.test(price) && Number(price) >= 0.01
  const validQuantity = /^[1-9]\d{0,6}$/.test(quantity)
  const total = validPrice && validQuantity ? Number(price) * Number(quantity) : null

  const place = useMutation({
    mutationFn: ({ key, order }) => api.post('/practice/orders', order, { headers: { 'Idempotency-Key': key } }),
    onSettled: (data, error) => {
      if (!error || error.status !== 0) attempt.current = null
      return onPlaced()
    },
  })

  function submit(event) {
    event.preventDefault()
    const order = { practiceMarketId: market.id, outcome, side, price: Number(price), quantity: Number(quantity) }
    const same = attempt.current && Object.keys(order).every((k) => attempt.current.order[k] === order[k])
    if (!same) attempt.current = { key: crypto.randomUUID(), order }
    place.mutate(attempt.current)
  }

  const change = (action) => () => {
    place.reset()
    action()
  }

  return (
    <Panel title="Limit order">
      <form onSubmit={submit} className="space-y-4">
        <div role="group" aria-label="Side" className="bg-ink flex gap-1 rounded-xl p-1">
          {['BUY', 'SELL'].map((value) => (
            <button key={value} type="button" aria-pressed={side === value} onClick={change(() => setSide(value))}
              className={toggle + (side === value ? 'bg-raised' : 'text-muted')}>
              {value === 'BUY' ? 'Buy' : 'Sell'}
            </button>
          ))}
        </div>
        <div role="group" aria-label="Outcome" className="flex gap-2">
          <button type="button" aria-pressed={outcome === 'YES'} onClick={change(() => onOutcome('YES'))}
            className={toggle + (outcome === 'YES' ? 'bg-yes text-ink' : 'bg-yes/15 text-yes')}>{labels.YES}</button>
          <button type="button" aria-pressed={outcome === 'NO'} onClick={change(() => onOutcome('NO'))}
            className={toggle + (outcome === 'NO' ? 'bg-no text-ink' : 'bg-no/15 text-no')}>{labels.NO}</button>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <div>
            <label htmlFor="price" className="mb-1 block text-sm font-medium">Price</label>
            <input id="price" inputMode="decimal" autoComplete="off" value={price} maxLength={4} aria-invalid={price !== '' && !validPrice}
              onChange={(e) => { place.reset(); setPrice(e.target.value) }} className={field} />
          </div>
          <div>
            <label htmlFor="quantity" className="mb-1 block text-sm font-medium">Shares</label>
            <input id="quantity" inputMode="numeric" autoComplete="off" value={quantity} maxLength={7} aria-invalid={quantity !== '' && !validQuantity}
              onChange={(e) => { place.reset(); setQuantity(e.target.value) }} className={field} />
          </div>
        </div>
        <p className="text-muted text-xs">Between 0.01 and 0.99. You never get a worse price than this.</p>
        <dl className="space-y-1 text-sm">
          <div className="flex justify-between">
            <dt className="text-muted">{side === 'BUY' ? 'Set aside now' : 'You receive at least'}</dt>
            <dd className="font-medium">{formatCredits(total)}</dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-muted">{side === 'BUY' ? 'Free practice credits' : 'Free shares'}</dt>
            <dd className="font-medium">{side === 'BUY' ? formatCredits(me.data?.practiceAvailable) : formatQuantity(free[outcome] ?? 0)}</dd>
          </div>
        </dl>
        {market.status !== 'OPEN' ? (
          <p className="text-muted text-sm">This market is not open for trading.</p>
        ) : me.data ? (
          <Button type="submit" variant={outcome === 'YES' ? 'yes' : 'no'} className="min-h-12 w-full" disabled={total == null || place.isPending}>
            <span className="line-clamp-1">{side === 'BUY' ? 'Buy' : 'Sell'} {labels[outcome]} at {validPrice ? formatPrice(Number(price)) : '-'}</span>
          </Button>
        ) : (
          <Link to="/login" state={{ from: location.pathname + location.search }}
            className="bg-brand text-ink hover:bg-text grid min-h-12 place-items-center rounded-xl px-4 text-center font-semibold transition-colors">
            Log in to trade
          </Link>
        )}
        {place.isError && (
          <p role="alert" className="text-no text-sm">{Object.values(place.error.errors)[0] ?? place.error.message}</p>
        )}
        {place.isSuccess && (
          <p role="status" className="bg-yes/12 rounded-xl p-3.5 text-sm leading-relaxed">{describe(place.data, labels[place.data.outcome])}</p>
        )}
      </form>
    </Panel>
  )
}
