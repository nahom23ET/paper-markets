import { Link } from 'react-router'

export function Panel({ title, action, className = '', children }) {
  return (
    <section className={'bg-panel border-line rounded-xl border p-4 sm:p-5 ' + className}>
      {(title || action) && (
        <div className="mb-4 flex items-center justify-between gap-3">
          <h2 className="text-lg font-semibold tracking-tight">{title}</h2>
          {action}
        </div>
      )}
      {children}
    </section>
  )
}

export function Button({ variant = 'primary', className = '', type = 'button', ...props }) {
  const styles = {
    primary: 'bg-brand text-ink hover:brightness-110',
    quiet: 'bg-raised text-text hover:brightness-125',
    yes: 'bg-yes text-ink hover:brightness-110',
    no: 'bg-no text-ink hover:brightness-110',
  }
  return (
    <button
      type={type}
      className={
        'min-h-11 rounded-xl px-4 py-2 font-semibold transition disabled:cursor-not-allowed disabled:opacity-50 ' +
        styles[variant] + ' ' + className
      }
      {...props}
    />
  )
}

/** `back` is [address, text], for pages that have nothing else to offer. */
export function ErrorNote({ error, onRetry, back }) {
  // Asking again does not help when the address itself is wrong.
  const final = error.status === 400 || error.status === 404
  return (
    <div role="alert" className="border-no/40 bg-no/10 rounded-xl border p-4 text-sm">
      <p>{error.message}</p>
      {onRetry && !final && (
        <button type="button" onClick={onRetry} className="mt-2 font-semibold underline">
          Try again
        </button>
      )}
      {back && final && <Link to={back[0]} className="mt-2 inline-block font-semibold underline">{back[1]}</Link>}
    </div>
  )
}

export function Empty({ children }) {
  return <p className="text-muted py-8 text-center text-sm">{children}</p>
}

export function Loading({ label = 'Loading' }) {
  return (
    <p role="status" className="text-muted animate-pulse py-8 text-center text-sm">
      {label}…
    </p>
  )
}

export function Pager({ page, totalPages, onPage }) {
  if (totalPages <= 1) return null
  return (
    <nav aria-label="Pages" className="mt-6 flex items-center justify-center gap-4 text-sm">
      <Button variant="quiet" disabled={page === 0} onClick={() => onPage(page - 1)}>
        Previous
      </Button>
      <span className="text-muted">
        Page {page + 1} of {totalPages}
      </span>
      <Button variant="quiet" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)}>
        Next
      </Button>
    </nav>
  )
}

/** Use inside a <dl>. */
export function Stat({ label, value, tone = '', hint }) {
  return (
    <div className="bg-panel border-line rounded-xl border p-4 sm:p-5">
      <dt className="text-muted text-sm">{label}</dt>
      <dd className={'mt-1 text-2xl font-semibold tracking-tight tabular-nums sm:text-3xl ' + tone}>{value}</dd>
      {hint && <dd className="text-muted mt-1.5 text-[13px]">{hint}</dd>}
    </div>
  )
}

export function PageTitle({ title, children }) {
  return (
    <div>
      <h1 className="text-3xl leading-tight font-semibold tracking-tight">{title}</h1>
      {children && <p className="text-muted mt-2 max-w-3xl text-[15px] leading-relaxed">{children}</p>}
    </div>
  )
}
