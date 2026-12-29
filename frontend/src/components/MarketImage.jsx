import { useState } from 'react'
import { Icon } from './icons.jsx'

const DRAWN = ['FOOTBALL', 'SOCCER', 'HOCKEY', 'TENNIS', 'BASEBALL', 'ESPORTS']

/** Sports without a drawing of their own get a trophy. */
function iconOf({ category, sport }) {
  if (!sport) return category
  if (sport === 'BASKETBALL') return 'SPORTS'
  return DRAWN.includes(sport) ? sport : 'leaderboard'
}

/** The exchange's picture, or the symbol of the category when there is none or it does not load. */
export default function MarketImage({ market, className = 'size-11 rounded-xl' }) {
  const [broken, setBroken] = useState(false)
  if (market.imageUrl && !broken) {
    return <img src={market.imageUrl} alt="" loading="lazy" onError={() => setBroken(true)} className={'shrink-0 object-cover ' + className} />
  }
  return (
    <span aria-hidden="true" className={'bg-raised text-muted grid shrink-0 place-items-center ' + className}>
      <Icon name={iconOf(market)} className="size-1/2" />
    </span>
  )
}
