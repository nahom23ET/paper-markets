import { useEffect } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigationType } from 'react-router'
import { Icon } from './icons.jsx'
import WakingUp from './WakingUp.jsx'
import { useAuthAction, useMe } from '../lib/auth.js'
import { useNewestVersion } from '../lib/version.js'
import { formatCredits } from '../lib/format.js'

const LINKS = [
  ['/', 'Markets', 'markets'],
  ['/practice', 'Practice', 'practice'],
  ['/portfolio', 'Portfolio', 'portfolio'],
  ['/analytics', 'Analytics', 'analytics'],
  ['/leaderboard', 'Leaderboard', 'leaderboard'],
]

function AccountMenu() {
  const me = useMe()
  const logout = useAuthAction('logout')
  if (me.isPending) return null
  if (!me.data) {
    return (
      <div className="flex items-center gap-2 text-sm font-semibold">
        <Link to="/login" className="hover:bg-raised grid min-h-10 place-items-center rounded-xl px-3.5 transition-colors">
          Log in
        </Link>
        <Link to="/signup" className="bg-brand text-ink hover:bg-text grid min-h-10 place-items-center rounded-xl px-4 font-semibold transition-colors">
          Sign up
        </Link>
      </div>
    )
  }
  return (
    <div className="flex items-center gap-2 text-sm sm:gap-4">
      <div className="text-right leading-tight">
        <div className={'text-xs ' + (me.data.demo ? 'text-brand font-semibold' : 'text-muted')}>{me.data.demo ? 'Demo account' : me.data.username}</div>
        <div className="font-semibold tabular-nums" data-testid="balance">
          {formatCredits(me.data.balance)} credits
        </div>
      </div>
      <button type="button" onClick={() => logout.mutate()} className="text-muted hover:text-text hover:bg-raised min-h-10 rounded-xl px-3 transition-colors">
        Log out
      </button>
    </div>
  )
}

/** A new page starts at the top. Going back leaves the position to the browser. */
function useScrollToTop() {
  const { pathname, search } = useLocation()
  const page = new URLSearchParams(search).get('page')
  const type = useNavigationType()
  useEffect(() => {
    if (type !== 'POP') window.scrollTo(0, 0)
  }, [pathname, page, type])
}

export default function Layout() {
  useNewestVersion()
  useScrollToTop()
  return (
    <div className="flex min-h-screen flex-col max-lg:pb-16">
      <header className="bg-ink border-line sticky top-0 z-20 border-b">
        <div className="mx-auto flex min-h-16 max-w-7xl items-center gap-x-8 px-4">
          <NavLink to="/" className="flex items-center gap-2.5 text-lg font-semibold tracking-tight whitespace-nowrap">
            <img src="/favicon.svg" alt="" className="size-8" />
            <span className="max-[430px]:sr-only">Paper Markets</span>
          </NavLink>
          <nav aria-label="Main" className="max-lg:bg-panel max-lg:border-line flex gap-1 text-sm max-lg:fixed max-lg:inset-x-0 max-lg:bottom-0 max-lg:z-20 max-lg:border-t max-lg:px-1 max-lg:pb-[env(safe-area-inset-bottom)]">
            {LINKS.map(([to, label, icon]) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  'flex items-center rounded-xl font-semibold transition-colors max-lg:min-h-15 max-lg:min-w-0 max-lg:flex-1 max-lg:flex-col max-lg:justify-center max-lg:gap-1 max-lg:text-[11px] lg:min-h-10 lg:px-3.5 ' +
                  (isActive ? 'text-brand lg:bg-raised lg:text-text' : 'text-muted hover:text-text')
                }
              >
                <Icon name={icon} className="size-5.5 lg:hidden" />
                {label}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto">
            <AccountMenu />
          </div>
        </div>
      </header>
      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6">
        <WakingUp />
        <Outlet />
      </main>
      <footer className="border-line text-muted mt-8 border-t px-4 py-6 text-center text-[13px]">
        Simulated credits only. No real money. Market data from Polymarket and Kalshi. Not affiliated
        with either.
      </footer>
    </div>
  )
}
