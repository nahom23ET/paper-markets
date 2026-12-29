import { useNavigate } from 'react-router'
import { useAuthAction } from '../lib/auth.js'

/** Logs a visitor in to an example account of their own, without a form. */
export default function DemoButton({ className = '', children = 'Try the demo' }) {
  const start = useAuthAction('demo')
  const navigate = useNavigate()
  async function open() {
    try {
      await start.mutateAsync()
    } catch {
      return // Shown below the button.
    }
    // By now the login page has already moved on by itself, and this button is gone.
    if (window.location.pathname !== '/portfolio') navigate('/portfolio')
  }

  return (
    <div className={className}>
      <button type="button" disabled={start.isPending}
        onClick={open}
        className="border-brand text-brand hover:bg-brand hover:text-ink min-h-11 w-full rounded-xl border-2 px-5 font-semibold transition-colors disabled:opacity-60">
        {start.isPending ? 'Preparing your demo…' : children}
      </button>
      {start.isError && <p role="alert" className="text-no mt-2 text-sm">{start.error.message}</p>}
    </div>
  )
}
