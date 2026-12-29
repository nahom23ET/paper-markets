import { useState } from 'react'
import { Icon } from './icons.jsx'

/** The exchange's picture, or the symbol of the category when there is none or it does not load. */
export default function MarketImage({ market, className = 'size-11 rounded-xl' }) {
  const [broken, setBroken] = useState(false)
  if (market.imageUrl && !broken) {
    return <img src={market.imageUrl} alt="" loading="lazy" onError={() => setBroken(true)} className={'shrink-0 object-cover ' + className} />
  }
  return (
    <span aria-hidden="true" className={'bg-raised text-brand grid shrink-0 place-items-center ' + className}>
      <Icon name={market.category} className="size-1/2" />
    </span>
  )
}
