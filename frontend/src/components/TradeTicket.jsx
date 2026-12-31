import { useMutation } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { api } from '../lib/api.js'
import { useMe, useRefreshMine } from '../lib/auth.js'
import { bestLevel } from '../lib/book.js'
import { formatCredits, formatPrice, formatQuantity, formatSigned, roundPrice } from '../lib/format.js'
import { Button, Panel } from './ui.jsx'

const toggle = 'flex-1 min-h-11 rounded-xl px-3 py-2 text-sm font-semibold transition-colors '

function Row({ label, children }) {
  return (
    <div className="flex justify-between">
      <dt className="text-muted">{label}</dt>
      <dd className="font-medium tabular-nums">{children}</dd>
    </div>
  )
}

function Receipt({ trade, label }) {
  return (
    <div role="status" className="border-yes/40 bg-yes/10 rounded-lg border p-3.5 text-sm leading-relaxed">
      {trade.side === 'BUY' ? 'Bought' : 'Sold'} {formatQuantity(trade.quantity)} {label} at {formatPrice(trade.price)} for{' '}
      {formatCredits(trade.amount)} credits.
      {trade.realizedPnl != null && ` Profit: ${formatSigned(trade.realizedPnl)}.`}
      {trade.quantity < trade.requestedQuantity &&
        ` Only ${formatQuantity(trade.quantity)} of ${formatQuantity(trade.requestedQuantity)} were available at that price.`}
    </div>
  )
}

export default function TradeTicket({ market, book, outcome, onOutcome, held }) {
  const me = useMe()
  const location = useLocation()
  const refreshMine = useRefreshMine()
  const [side, setSide] = useState('BUY')
  const [quantity, setQuantity] = useState('10')
  // One key per intended trade. It is kept after a network failure, so trying again cannot buy twice.
  const attempt = useRef(null)

  const labels = { YES: market.yesLabel, NO: market.noLabel }
  const level = bestLevel(book, outcome, side)
  const shares = Number(quantity)
  const valid = shares > 0 && /^\d+(\.\d{1,2})?$/.test(quantity)
  // The server fills at most what is on offer at the best price, in hundredths of a share.
  const offered = level ? Math.floor(roundPrice(level.size * 100)) / 100 : 0
  const filled = level && valid ? Math.min(shares, offered) : null
  const total = filled == null ? null : level.price * filled
  const open = market.status === 'OPEN'

  const trade = useMutation({
    mutationFn: ({ key, order }) => api.post('/trades', order, { headers: { 'Idempotency-Key': key } }),
    onSettled: (data, error) => {
      if (!error || error.status !== 0) attempt.current = null
      return refreshMine()
    },
  })

  function submit(event) {
    event.preventDefault()
    const wanted = { marketId: market.id, outcome, side, quantity: shares }
    const same = attempt.current && Object.keys(wanted).every((k) => attempt.current.order[k] === wanted[k])
    if (!same) attempt.current = { key: crypto.randomUUID(), order: { ...wanted, limitPrice: level.price } }
    trade.mutate(attempt.current)
  }

  const change = (action) => () => {
    trade.reset()
    action()
  }

  return (
    <Panel title="Trade">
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
          {['YES', 'NO'].map((value) => {
            const color = value === 'YES' ? (outcome === value ? 'bg-yes text-ink' : 'bg-yes/15 text-yes') : outcome === value ? 'bg-no text-ink' : 'bg-no/15 text-no'
            return (
              <button key={value} type="button" aria-pressed={outcome === value} onClick={change(() => onOutcome(value))}
                className={toggle + 'min-w-0 ' + color}>
                <span className="block truncate">{labels[value]}</span>
                <span className="block text-xl leading-tight font-semibold tabular-nums">{formatPrice(bestLevel(book, value, side)?.price)}</span>
              </button>
            )
          })}
        </div>
        <div>
          <label htmlFor="shares" className="mb-1 flex justify-between text-sm font-medium">
            Shares
            {side === 'SELL' && held[outcome] > 0 && (
              <button type="button" className="text-brand" onClick={change(() => setQuantity(String(held[outcome])))}>
                Sell all {formatQuantity(held[outcome])}
              </button>
            )}
          </label>
          <input id="shares" inputMode="decimal" value={quantity} maxLength={10} autoComplete="off"
            aria-invalid={quantity !== '' && !valid}
            onChange={(e) => { trade.reset(); setQuantity(e.target.value) }}
            className="field w-full text-lg! font-semibold tabular-nums" />
          <div className="mt-2 flex gap-1.5">
            {[10, 50, 100].map((step) => (
              <button key={step} type="button" onClick={change(() => setQuantity(String(Math.round(((valid ? shares : 0) + step) * 100) / 100)))}
                className="bg-raised hover:bg-line min-h-9 flex-1 rounded-lg text-sm font-semibold transition-colors">
                +{step}
              </button>
            ))}
          </div>
        </div>
        <dl className="space-y-1.5 text-sm">
          <Row label="Best price">{formatPrice(level?.price)}</Row>
          <Row label="Available at that price">{formatQuantity(level?.size)}</Row>
          <Row label={side === 'BUY' ? 'Cost' : 'You receive'}>{formatCredits(total)}</Row>
          <Row label="You hold">{formatQuantity(held[outcome] ?? 0)}</Row>
          {side === 'BUY' && (
            <div className="border-line mt-3 flex items-end justify-between gap-3 border-t pt-3">
              <dt className="text-muted min-w-0">Profit if {labels[outcome]}</dt>
              <dd className="text-yes text-2xl leading-none font-semibold tabular-nums">{formatSigned(filled == null ? null : filled - total)}</dd>
            </div>
          )}
          {side === 'BUY' && <Row label={'Total back if ' + labels[outcome]}>{formatCredits(filled)}</Row>}
          {side === 'BUY' && <Row label={'Loss if ' + labels[outcome === 'YES' ? 'NO' : 'YES']}>{formatSigned(total == null ? null : -total)}</Row>}
        </dl>
        {filled != null && filled < shares && (
          <p className="bg-raised rounded-lg p-3 text-sm">
            Only {formatQuantity(filled)} of {formatQuantity(shares)} shares can be {side === 'BUY' ? 'bought' : 'sold'} at this price right now. The numbers above are for {formatQuantity(filled)}.
          </p>
        )}
        {!open ? (
          <p className="text-muted text-sm">This market is not open for trading.</p>
        ) : me.data ? (
          <Button type="submit" variant={outcome === 'YES' ? 'yes' : 'no'} className="min-h-12 w-full"
            disabled={!valid || !level || book.stale || trade.isPending}>
            <span className="line-clamp-1">{side === 'BUY' ? 'Buy' : 'Sell'} {labels[outcome]}</span>
          </Button>
        ) : (
          <Link to="/login" state={{ from: location.pathname + location.search }}
            className="bg-brand text-ink hover:bg-text grid min-h-12 place-items-center rounded-xl px-4 text-center font-semibold transition-colors">
            Log in to trade
          </Link>
        )}
        {open && book?.stale && <p className="text-muted text-sm">Waiting for a fresh price from the exchange.</p>}
        {trade.isError && <p role="alert" className="text-no text-sm">{trade.error.message}</p>}
        {trade.isSuccess && <Receipt trade={trade.data} label={labels[trade.data.outcome]} />}
      </form>
    </Panel>
  )
}
