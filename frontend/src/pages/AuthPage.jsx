import { useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { Button, Panel } from '../components/ui.jsx'
import { useAuthAction, useMe } from '../lib/auth.js'

const TEXT = {
  login: { title: 'Log in', button: 'Log in', other: '/signup', prompt: 'New here?', link: 'Create an account' },
  signup: { title: 'Create an account', button: 'Sign up', other: '/login', prompt: 'Have an account?', link: 'Log in' },
}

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
        className="bg-ink border-line w-full rounded-lg border px-3 py-2"
        {...props}
      />
      {note && (
        <p id={id + '-note'} className={'mt-1 text-xs ' + (error ? 'text-no' : 'text-muted')}>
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
  const change = (e) => setForm({ ...form, [e.target.name]: e.target.value })
  const errors = submit.error?.errors ?? {}
  const signup = mode === 'signup'

  if (me.data) return <Navigate to={location.state?.from ?? '/'} replace />

  return (
    <Panel className="mx-auto mt-10 max-w-sm">
      <h1 className="mb-1 text-xl font-bold">{text.title}</h1>
      {signup && <p className="text-muted mb-4 text-sm">You start with 10,000 simulated credits.</p>}
      <form
        className="mt-4 space-y-4"
        onSubmit={(e) => {
          e.preventDefault()
          submit.mutate(form)
        }}
      >
        <Field label="Username" name="username" required maxLength={20} autoComplete="username"
          value={form.username} onChange={change} error={errors.username}
          hint={signup ? '3 to 20 letters, digits or underscores. Shown on the leaderboard.' : undefined} />
        <Field label="Password" name="password" type="password" required maxLength={72}
          autoComplete={signup ? 'new-password' : 'current-password'}
          value={form.password} onChange={change} error={errors.password}
          hint={signup ? 'At least 10 characters.' : undefined} />
        {submit.isError && Object.keys(errors).length === 0 && (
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
  )
}
