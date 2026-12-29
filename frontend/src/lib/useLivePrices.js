import { useEffect, useState } from 'react'
import { serverAwake } from './api.js'

const NONE = {}
export const IDLE_AFTER = 10 * 60_000
const SIGNS_OF_LIFE = ['pointermove', 'pointerdown', 'keydown', 'scroll']

/** Live quotes for these markets, keyed by market id. The browser reconnects by itself. */
export function useLivePrices(marketIds) {
  const key = [...marketIds].sort((a, b) => a - b).join(',')
  const [live, setLive] = useState({ key: '', quotes: NONE })

  useEffect(() => {
    if (!key || typeof EventSource === 'undefined') return undefined
    let source
    let wanted = false
    let idleTimer
    const onQuote = (event) => {
      const quote = JSON.parse(event.data)
      setLive((current) => ({
        key,
        quotes: { ...(current.key === key ? current.quotes : NONE), [quote.marketId]: quote },
      }))
    }
    const stop = () => {
      wanted = false
      source?.close()
      source = undefined
    }
    const start = async () => {
      if (wanted) return
      wanted = true
      await serverAwake()
      if (!wanted || source) return
      source = new EventSource('/api/v1/stream/prices?marketIds=' + key)
      source.addEventListener('quote', onQuote)
    }
    // A tab nobody looks at or touches needs no live prices, and must not keep the server awake.
    const update = () => {
      clearTimeout(idleTimer)
      if (document.hidden) {
        stop()
      } else {
        idleTimer = setTimeout(stop, IDLE_AFTER)
        start()
      }
    }
    update()
    document.addEventListener('visibilitychange', update)
    SIGNS_OF_LIFE.forEach((name) => window.addEventListener(name, update, { passive: true }))
    return () => {
      clearTimeout(idleTimer)
      stop()
      document.removeEventListener('visibilitychange', update)
      SIGNS_OF_LIFE.forEach((name) => window.removeEventListener(name, update))
    }
  }, [key])

  return live.key === key ? live.quotes : NONE
}
