import { useState } from 'react'
import { Icon } from './icons.jsx'

const DRAWN = ['FOOTBALL', 'SOCCER', 'HOCKEY', 'TENNIS', 'BASEBALL', 'ESPORTS']

/** Sports without a drawing of their own get a trophy. */
function iconOf({ category, sport }) {
  if (!sport) return category
  if (sport === 'BASKETBALL') return 'SPORTS'
  return DRAWN.includes(sport) ? sport : 'leaderboard'
}

// Many logos are dark and made for white pages, so they get a light plate.
const plate = 'bg-text overflow-hidden rounded-full'

/**
 * The team or both teams of a game, else the exchange's picture, else the symbol of the category.
 * A picture that does not load makes way for the next choice. `cover` asks for the wide picture.
 */
export default function MarketImage({ market, cover = false, className = 'size-11 rounded-xl' }) {
  const [broken, setBroken] = useState([])
  const fail = (url) => setBroken((urls) => [...urls, url])
  const logos = cover ? [] : [market.logoUrl, market.otherLogoUrl].filter((url) => url && !broken.includes(url))
  const logo = (url, position) => (
    <span key={url} className={plate + ' ' + position}>
      <img src={url} alt="" loading="lazy" onError={() => fail(url)} className="size-full object-contain p-[8%]" />
    </span>
  )
  if (logos.length === 2) {
    return (
      <span aria-hidden="true" className={'relative shrink-0 ' + className}>
        {logo(logos[0], 'absolute top-0 left-0 size-[66%]')}
        {logo(logos[1], 'ring-panel absolute right-0 bottom-0 size-[66%] ring-2')}
      </span>
    )
  }
  if (logos.length === 1) {
    return <span aria-hidden="true" className={'shrink-0 ' + className}>{logo(logos[0], 'block size-full')}</span>
  }
  if (market.imageUrl && !broken.includes(market.imageUrl)) {
    return <img src={market.imageUrl} alt="" loading="lazy" onError={() => fail(market.imageUrl)} className={'shrink-0 object-cover ' + className} />
  }
  return (
    <span aria-hidden="true" className={'bg-raised text-muted grid shrink-0 place-items-center ' + className}>
      <Icon name={iconOf(market)} className="size-1/2" />
    </span>
  )
}
