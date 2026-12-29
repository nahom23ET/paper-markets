import { useEffect, useState } from 'react'

const NONE = {}

/** Live quotes for these markets, keyed by market id. The browser reconnects by itself. */
export function useLivePrices(marketIds) {
  const key = [...marketIds].sort((a, b) => a - b).join(',')
  const [live, setLive] = useState({ key: '', quotes: NONE })

  useEffect(() => {
    if (!key || typeof EventSource === 'undefined') return undefined
    let source
    const onQuote = (event) => {
      const quote = JSON.parse(event.data)
      setLive((current) => ({
        key,
        quotes: { ...(current.key === key ? current.quotes : NONE), [quote.marketId]: quote },
      }))
    }
    // A tab nobody looks at needs no live prices, and must not keep the server awake.
    const update = () => {
      if (document.hidden) {
        source?.close()
        source = undefined
      } else if (!source) {
        source = new EventSource('/api/v1/stream/prices?marketIds=' + key)
        source.addEventListener('quote', onQuote)
      }
    }
    update()
    document.addEventListener('visibilitychange', update)
    return () => {
      document.removeEventListener('visibilitychange', update)
      source?.close()
    }
  }, [key])

  return live.key === key ? live.quotes : NONE
}
