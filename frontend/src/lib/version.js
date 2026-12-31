import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router'

const EVERY = 5 * 60_000

/** The name of the main script changes with every release, so it says which version a page is. */
const scriptIn = (page) => page.querySelector('script[type="module"][src^="/assets/"]')?.getAttribute('src')

async function hasNewVersion() {
  const mine = scriptIn(document)
  if (!mine) return false
  try {
    const response = await fetch('/', { cache: 'no-store' })
    if (!response.ok) return false
    const newest = scriptIn(new DOMParser().parseFromString(await response.text(), 'text/html'))
    return Boolean(newest) && newest !== mine
  } catch {
    return false
  }
}

const isTyping = () => document.activeElement?.matches('input, select, textarea') ?? false

/**
 * Phones keep tabs open for days. Loads a new release when somebody comes back to the tab or goes
 * to another page, but never while they are typing or looking at the page.
 */
export function useNewestVersion(reload = () => window.location.reload()) {
  const { pathname } = useLocation()
  const outdated = useRef(false)
  const latest = useRef(reload)
  const shown = useRef(pathname)

  useEffect(() => {
    latest.current = reload
  })

  useEffect(() => {
    if (shown.current === pathname) return
    shown.current = pathname
    if (outdated.current) latest.current()
  }, [pathname])

  useEffect(() => {
    const check = async () => {
      outdated.current ||= await hasNewVersion()
    }
    const onReturn = async () => {
      if (document.visibilityState !== 'visible') return
      await check()
      if (outdated.current && !isTyping()) latest.current()
    }
    const timer = setInterval(check, EVERY)
    document.addEventListener('visibilitychange', onReturn)
    return () => {
      clearInterval(timer)
      document.removeEventListener('visibilitychange', onReturn)
    }
  }, [])
}
