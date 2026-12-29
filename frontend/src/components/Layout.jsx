import { Link, NavLink, Outlet } from 'react-router'
import { useAuthAction, useMe } from '../lib/auth.js'
import { formatCredits } from '../lib/format.js'

const LINKS = [['/', 'Markets'], ['/practice', 'Practice'], ['/portfolio', 'Portfolio'], ['/analytics', 'Analytics'], ['/leaderboard', 'Leaderboard']]

function AccountMenu() {
  const me = useMe()
  const logout = useAuthAction('logout')
  if (me.isPending) return null
  if (!me.data) {
    return (
      <div className="flex items-center gap-2 text-sm font-semibold">
        <Link to="/login" className="px-3 py-1.5">
          Log in
        </Link>
        <Link to="/signup" className="bg-brand text-ink rounded-lg px-3 py-1.5">
          Sign up
        </Link>
      </div>
    )
  }
  return (
    <div className="flex items-center gap-4 text-sm">
      <div className="text-right leading-tight">
        <div className="text-muted text-xs">{me.data.username}</div>
        <div className="font-semibold" data-testid="balance">
          {formatCredits(me.data.balance)} credits
        </div>
      </div>
      <button type="button" onClick={() => logout.mutate()} className="text-muted hover:text-text">
        Log out
      </button>
    </div>
  )
}

export default function Layout() {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="bg-ink/90 border-line sticky top-0 z-10 border-b backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center gap-x-6 gap-y-2 px-4 py-3">
          <NavLink to="/" className="flex items-center gap-2 text-lg font-bold">
            <img src="/favicon.svg" alt="" className="size-7" />
            Paper Markets
          </NavLink>
          <nav aria-label="Main" className="flex flex-wrap gap-1 text-sm">
            {LINKS.map(([to, label]) => (
              <NavLink
                key={to}
                to={to}
                end={to === '/'}
                className={({ isActive }) =>
                  'rounded-lg px-3 py-1.5 font-medium ' +
                  (isActive ? 'bg-raised text-text' : 'text-muted hover:text-text')
                }
              >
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
      <footer className="border-line text-muted border-t px-4 py-5 text-center text-xs">
        Simulated credits only. No real money. Market data from Polymarket and Kalshi. Not affiliated
        with either.
      </footer>
    </div>
  )
}
