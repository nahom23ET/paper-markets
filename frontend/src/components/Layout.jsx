import { Link, NavLink, Outlet } from 'react-router'
import { Icon } from './icons.jsx'
import { useAuthAction, useMe } from '../lib/auth.js'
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
        <Link to="/signup" className="bg-brand text-ink hover:bg-text grid min-h-10 place-items-center rounded-xl px-4 font-bold transition-colors">
          Sign up
        </Link>
      </div>
    )
  }
  return (
    <div className="flex items-center gap-2 text-sm sm:gap-4">
      <div className="text-right leading-tight">
        <div className="text-muted text-xs">{me.data.username}</div>
        <div className="font-bold tabular-nums" data-testid="balance">
          {formatCredits(me.data.balance)} credits
        </div>
      </div>
      <button type="button" onClick={() => logout.mutate()} className="text-muted hover:text-text hover:bg-raised min-h-10 rounded-xl px-3 transition-colors">
        Log out
      </button>
    </div>
  )
}

export default function Layout() {
  return (
    <div className="flex min-h-screen flex-col max-md:pb-16">
      <header className="bg-ink sticky top-0 z-20">
        <div className="mx-auto flex min-h-16 max-w-7xl items-center gap-x-8 px-4">
          <NavLink to="/" className="flex items-center gap-2.5 text-lg font-extrabold tracking-tight whitespace-nowrap">
            <img src="/favicon.svg" alt="" className="size-8" />
            <span className="max-[430px]:sr-only">Paper Markets</span>
          </NavLink>
          <nav aria-label="Main" className="max-md:bg-panel max-md:border-line flex gap-1 text-sm max-md:fixed max-md:inset-x-0 max-md:bottom-0 max-md:z-20 max-md:border-t max-md:px-1 max-md:pb-[env(safe-area-inset-bottom)]">
            {LINKS.map(([to, label, icon]) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  'flex items-center rounded-xl font-semibold transition-colors max-md:min-h-15 max-md:min-w-0 max-md:flex-1 max-md:flex-col max-md:justify-center max-md:gap-1 max-md:text-[11px] md:min-h-10 md:px-3.5 ' +
                  (isActive ? 'text-brand md:bg-raised md:text-text' : 'text-muted hover:text-text')
                }
              >
                <Icon name={icon} className="size-5.5 md:hidden" />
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
        <Outlet />
      </main>
      <footer className="border-line text-muted mt-8 border-t px-4 py-6 text-center text-[13px]">
        Simulated credits only. No real money. Market data from Polymarket and Kalshi. Not affiliated
        with either.
      </footer>
    </div>
  )
}
