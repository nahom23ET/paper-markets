import { Link } from 'react-router'
import { buyPrices, chance, formatChance, formatCompact, formatDate } from '../lib/format.js'
import { SOURCES } from '../lib/markets.js'
import BuyLinks from './BuyLinks.jsx'
import { Live, OddsBar } from './Chance.jsx'
import MarketImage from './MarketImage.jsx'

export default function MarketCard({ market, quote }) {
  const now = quote ? { ...market, ...quote } : market
  const value = chance(now)
  // "Houston wins" needs the game it belongs to.
  const context = market.eventTitle && !market.title.includes(market.eventTitle) ? market.eventTitle : null
  const url = '/markets/' + market.id
  return (
    <article className="bg-panel border-line hover:border-muted/50 group flex flex-col rounded-xl border p-4 transition-colors">
      <div className="mb-4 flex items-start gap-3">
        <MarketImage market={market} className="size-10 rounded-lg" />
        <div className="min-w-0 flex-1">
          <h3 className="line-clamp-3 text-[15px] leading-snug font-semibold">
            <Link to={url} className="underline-offset-4 group-hover:underline">
              {market.title}
            </Link>
          </h3>
          {context && <p className="text-muted mt-0.5 truncate text-[13px]">{context}</p>}
        </div>
        <span className="text-xl leading-tight font-semibold tabular-nums"><Live value={value}>{formatChance(value)}</Live></span>
      </div>
      <div className="mt-auto space-y-3">
        <OddsBar value={value} />
        <BuyLinks market={market} prices={buyPrices(now)} url={url} />
        <p className="text-muted flex justify-between gap-2 text-[13px]">
          <span>{formatCompact(market.volume24h)} today</span>
          <span className="truncate">{SOURCES[market.source]} · {formatDate(market.closesAt)}</span>
        </p>
      </div>
    </article>
  )
}
