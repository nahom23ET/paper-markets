import { Link } from 'react-router'
import { buyPrices, chance, formatChance, formatCompact } from '../lib/format.js'
import { CATEGORIES } from '../lib/markets.js'
import BuyLinks from './BuyLinks.jsx'
import { Live, OddsBar } from './Chance.jsx'
import MarketImage from './MarketImage.jsx'
import Trend from './Trend.jsx'

const LABELS = Object.fromEntries(CATEGORIES)

function Pick({ market, quote, lead }) {
  const now = quote ? { ...market, ...quote } : market
  const value = chance(now)
  const url = '/markets/' + market.id
  return (
    <li
      className={
        'group bg-panel border-line hover:border-muted/50 flex w-[82%] shrink-0 snap-start flex-col overflow-hidden rounded-xl border transition-colors sm:w-auto ' +
        (lead ? 'sm:col-span-2 lg:row-span-2' : '')
      }
    >
      <MarketImage cover market={market} className={'min-h-0 w-full flex-1 ' + (lead ? 'basis-40 sm:basis-64' : 'basis-40 sm:basis-32')} />
      <div className={'space-y-3 p-4 ' + (lead ? 'lg:space-y-4 lg:p-6' : '')}>
        <p className="text-muted text-[13px]">{LABELS[market.category]} · {formatCompact(market.volume24h)} today</p>
        <div className={'flex items-start justify-between gap-4 ' + (lead ? '' : 'sm:min-h-16')}>
          <h3 className={'line-clamp-3 min-w-0 font-semibold ' + (lead ? 'text-lg leading-tight lg:text-[1.75rem]' : 'text-[15px] leading-snug')}>
            <Link to={url} className="underline-offset-4 group-hover:underline">{market.title}</Link>
          </h3>
          <span className={'leading-none font-semibold tabular-nums ' + (lead ? 'text-3xl lg:text-5xl' : 'text-2xl')}>
            <Live value={value}>{formatChance(value)}</Live>
          </span>
        </div>
        {lead && <div className="max-sm:hidden"><Trend marketId={market.id} now={value} /></div>}
        <OddsBar value={value} />
        <BuyLinks market={market} prices={buyPrices(now)} url={url} />
      </div>
    </li>
  )
}

/** The most traded open questions. The first is the largest. Phones swipe through them. */
export default function HotPicks({ markets, quotes }) {
  return (
    <section aria-labelledby="hot" className="mb-10">
      <h2 id="hot" className="mb-4 text-2xl font-semibold">Hottest right now</h2>
      <ul className="-mx-4 flex snap-x scroll-px-4 gap-3 overflow-x-auto px-4 [scrollbar-width:none] sm:mx-0 sm:grid sm:grid-cols-2 sm:gap-4 sm:overflow-visible sm:px-0 lg:grid-cols-4">
        {markets.map((market, i) => (
          <Pick key={market.id} market={market} quote={quotes[market.id]} lead={i === 0} />
        ))}
      </ul>
    </section>
  )
}
