import { Link } from 'react-router'
import { buyPrices, chance, formatCompact, formatDate, formatPrice } from '../lib/format.js'
import { SOURCES } from '../lib/markets.js'
import Chance from './Chance.jsx'
import MarketImage from './MarketImage.jsx'

const side = 'flex min-h-11 items-center justify-between gap-2 rounded-xl px-3 text-sm font-semibold transition-colors '

export default function MarketCard({ market, quote }) {
  const now = quote ? { ...market, ...quote } : market
  const prices = buyPrices(now)
  const url = '/markets/' + market.id
  return (
    <article className="bg-panel hover:bg-raised/70 group flex flex-col rounded-2xl p-4 transition-colors">
      <div className="flex items-start gap-3">
        <MarketImage market={market} />
        <h3 className="line-clamp-3 min-w-0 flex-1 text-[15px] leading-snug font-semibold">
          <Link to={url} className="decoration-brand underline-offset-4 group-hover:underline">
            {market.title}
          </Link>
        </h3>
        <Chance value={chance(now)} />
      </div>
      <div className="mt-auto grid grid-cols-2 gap-2 pt-5">
        <Link to={url + '?outcome=YES'} className={side + 'bg-yes/12 text-yes hover:bg-yes hover:text-ink'}>
          <span className="truncate">{market.yesLabel}</span> <span className="tabular-nums">{formatPrice(prices.yes)}</span>
        </Link>
        <Link to={url + '?outcome=NO'} className={side + 'bg-no/12 text-no hover:bg-no hover:text-ink'}>
          <span className="truncate">{market.noLabel}</span> <span className="tabular-nums">{formatPrice(prices.no)}</span>
        </Link>
      </div>
      <div className="text-muted mt-3.5 flex justify-between gap-2 text-[13px]">
        <span>{formatCompact(market.volume24h)} today</span>
        <span className="truncate">
          {SOURCES[market.source]} · {formatDate(market.closesAt)}
        </span>
      </div>
    </article>
  )
}
