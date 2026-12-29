import { Link } from 'react-router'
import { buyPrices, chance, formatChance, formatCompact, formatDate, formatPrice } from '../lib/format.js'
import { SOURCES } from '../lib/markets.js'

export default function MarketCard({ market, quote }) {
  const now = quote ? { ...market, ...quote } : market
  const prices = buyPrices(now)
  const url = '/markets/' + market.id
  return (
    <article className="bg-panel border-line hover:border-brand/60 flex flex-col rounded-xl border p-4 transition">
      <div className="flex items-start gap-3">
        {market.imageUrl ? (
          <img src={market.imageUrl} alt="" loading="lazy" className="size-10 rounded-lg object-cover" />
        ) : (
          <span aria-hidden="true" className="bg-raised text-muted grid size-10 shrink-0 place-items-center rounded-lg font-bold">
            {market.title[0]}
          </span>
        )}
        <h3 className="line-clamp-3 flex-1 text-sm leading-snug font-semibold">
          <Link to={url} className="hover:underline">
            {market.title}
          </Link>
        </h3>
        <div className="text-right">
          <div className="text-lg leading-none font-bold">{formatChance(chance(now))}</div>
          <div className="text-muted text-xs">chance</div>
        </div>
      </div>
      <div className="mt-auto grid grid-cols-2 gap-2 pt-4 text-sm font-semibold">
        <Link to={url + '?outcome=YES'} className="bg-yes/15 text-yes hover:bg-yes/25 flex justify-center gap-1 rounded-lg px-2 py-2">
          <span className="truncate">{market.yesLabel}</span> <span>{formatPrice(prices.yes)}</span>
        </Link>
        <Link to={url + '?outcome=NO'} className="bg-no/15 text-no hover:bg-no/25 flex justify-center gap-1 rounded-lg px-2 py-2">
          <span className="truncate">{market.noLabel}</span> <span>{formatPrice(prices.no)}</span>
        </Link>
      </div>
      <div className="text-muted mt-3 flex justify-between text-xs">
        <span>{formatCompact(market.volume24h)} traded today</span>
        <span>
          {SOURCES[market.source]} · {formatDate(market.closesAt)}
        </span>
      </div>
    </article>
  )
}
