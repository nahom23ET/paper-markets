import { Link } from 'react-router'
import { formatPrice } from '../lib/format.js'

const side = 'flex min-h-11 min-w-0 items-center justify-between gap-2 rounded-lg px-3 text-sm font-semibold transition-colors '

/** The two ways to bet on a question, each with its price now. */
export default function BuyLinks({ market, prices, url }) {
  return (
    <div className="grid grid-cols-2 gap-2">
      <Link to={url + '?outcome=YES'} className={side + 'bg-yes/14 text-yes hover:bg-yes hover:text-ink'}>
        <span className="truncate">{market.yesLabel}</span> <span className="tabular-nums">{formatPrice(prices.yes)}</span>
      </Link>
      <Link to={url + '?outcome=NO'} className={side + 'bg-no/14 text-no hover:bg-no hover:text-ink'}>
        <span className="truncate">{market.noLabel}</span> <span className="tabular-nums">{formatPrice(prices.no)}</span>
      </Link>
    </div>
  )
}
