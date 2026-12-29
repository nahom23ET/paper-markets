export function Panel({ title, action, className = '', children }) {
  return (
    <section className={'bg-panel border-line rounded-xl border p-4 ' + className}>
      {(title || action) && (
        <div className="mb-3 flex items-center justify-between gap-3">
          <h2 className="font-semibold">{title}</h2>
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
        'rounded-lg px-4 py-2 font-semibold transition disabled:cursor-not-allowed disabled:opacity-50 ' +
        styles[variant] + ' ' + className
      }
      {...props}
    />
  )
}

export function ErrorNote({ error, onRetry }) {
  return (
    <div role="alert" className="border-no/40 bg-no/10 rounded-lg border p-3 text-sm">
      <p>{error.message}</p>
      {onRetry && (
        <button type="button" onClick={onRetry} className="mt-2 font-semibold underline">
          Try again
        </button>
      )}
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
    <div className="bg-panel border-line rounded-xl border p-4">
      <dt className="text-muted text-sm">{label}</dt>
      <dd className={'mt-1 text-2xl font-semibold ' + tone}>{value}</dd>
      {hint && <dd className="text-muted mt-1 text-xs">{hint}</dd>}
    </div>
  )
}
