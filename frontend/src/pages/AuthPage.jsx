import { useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { Button, Panel } from '../components/ui.jsx'
import { useAuthAction, useMe } from '../lib/auth.js'

const TEXT = {
  login: { title: 'Log in', button: 'Log in', other: '/signup', prompt: 'New here?', link: 'Create an account' },
  signup: { title: 'Create an account', button: 'Sign up', other: '/login', prompt: 'Have an account?', link: 'Log in' },
}

/** Says what is wrong with a new username while it is typed. A short one may just not be finished yet. */
function usernameProblem(name) {
  if (name.includes('@')) return 'Pick a username here, not an email address.'
  if (/[^A-Za-z0-9_]/.test(name)) return 'Use only letters, digits and underscores.'
  if (name.length > 20) return 'Use at most 20 characters. This has ' + name.length + '.'
}

const STEPS = 'M0 190H40V205H85V170H120V182H160V130H205V150H240V96H285V112H320V60H365V24H400'

function Field({ label, error, hint, ...props }) {
  const id = 'field-' + props.name
  const note = error ?? hint
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium">
        {label}
      </label>
      <input
        id={id}
        aria-invalid={Boolean(error)}
        aria-describedby={note ? id + '-note' : undefined}
        className="field w-full"
        {...props}
      />
      {note && (
        <p id={id + '-note'} className={'mt-1.5 text-[13px] ' + (error ? 'text-no' : 'text-muted')}>
          {note}
        </p>
      )}
    </div>
  )
}

export default function AuthPage({ mode }) {
  const text = TEXT[mode]
  const me = useMe()
  const location = useLocation()
  const submit = useAuthAction(mode)
  const [form, setForm] = useState({ username: '', password: '' })
  const signup = mode === 'signup'
  const username = form.username.trim()
  const errors = { ...submit.error?.errors }
  if (signup) errors.username = usernameProblem(username) ?? errors.username
  // An answer about the old text says nothing about the new one.
  const change = (e) => {
    setForm({ ...form, [e.target.name]: e.target.value })
    if (submit.isError) submit.reset()
  }

  if (me.data) return <Navigate to={me.data.demo ? '/portfolio' : (location.state?.from ?? '/')} replace />

  return (
    <div className="bg-panel mx-auto mt-2 grid max-w-5xl overflow-hidden rounded-3xl sm:mt-8 md:grid-cols-2">
      <div className="bg-brand text-ink relative flex min-h-44 flex-col justify-between overflow-hidden p-6 sm:p-10 md:min-h-136">
        <p className="relative max-w-xs text-2xl leading-[1.1] font-semibold tracking-tight sm:text-4xl">Put your forecasts to the test</p>
        <svg viewBox="0 0 400 260" preserveAspectRatio="none" aria-hidden="true" className="absolute inset-x-0 bottom-0 h-3/5 w-full">
          <path d={STEPS + 'V260H0Z'} className="fill-ink/12" />
          <path d={STEPS} fill="none" className="stroke-ink" strokeWidth="4" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
        </svg>
      </div>
      <Panel className="self-center rounded-none! sm:p-10!">
      <h1 className="mb-1 text-3xl font-semibold tracking-tight">{text.title}</h1>
      {signup && <p className="text-muted mb-4 text-sm">You start with 10,000 simulated credits.</p>}
      <form
        className="mt-4 space-y-4"
        onSubmit={(e) => {
          e.preventDefault()
          submit.mutate({ ...form, username })
        }}
      >
        <Field label="Username" name="username" required autoComplete="username" autoCapitalize="none" autoCorrect="off" spellCheck={false}
          value={form.username} onChange={change} error={errors.username}
          hint={signup ? '3 to 20 letters, digits or underscores. Shown on the leaderboard.' : undefined} />
        <Field label="Password" name="password" type="password" required
          autoComplete={signup ? 'new-password' : 'current-password'}
          value={form.password} onChange={change} error={errors.password}
          hint={signup ? 'At least 10 characters.' : undefined} />
        {submit.isError && Object.keys(submit.error.errors ?? {}).length === 0 && (
          <p role="alert" className="text-no text-sm">
            {submit.error.message}
          </p>
        )}
        <Button type="submit" className="w-full" disabled={submit.isPending}>
          {text.button}
        </Button>
      </form>
      <p className="text-muted mt-4 text-center text-sm">
        {text.prompt}{' '}
        <Link to={text.other} state={location.state} className="text-brand font-semibold">
          {text.link}
        </Link>
      </p>
      </Panel>
    </div>
  )
}
