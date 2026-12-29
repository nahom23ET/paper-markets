export class ApiError extends Error {
  constructor(status, problem) {
    super(problem?.detail ?? 'Something went wrong. Please try again.')
    this.status = status
    this.code = problem?.code ?? 'UNKNOWN'
    this.errors = problem?.errors ?? {}
    this.problem = problem
  }
}

function csrfToken() {
  const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : null
}

// The host puts a quiet server to sleep after 5 minutes. Every request to a sleeping server would
// start its own copy, so one goes first and the others wait for its answer.
const AWAKE_FOR = 4 * 60_000
let lastAnswer = -Infinity
let starting = null

async function send(url, options) {
  while (starting) await starting
  if (performance.now() - lastAnswer < AWAKE_FOR) {
    const response = await fetch(url, options)
    lastAnswer = performance.now()
    return response
  }
  let done
  starting = new Promise((resolve) => (done = resolve))
  try {
    const response = await fetch(url, options)
    lastAnswer = performance.now()
    return response
  } finally {
    starting = null
    done()
  }
}

/** Resolves once the server is awake. Costs nothing when it answered recently. */
export async function serverAwake() {
  while (starting) await starting
  if (performance.now() - lastAnswer >= AWAKE_FOR) {
    await send('/api/v1/auth/csrf', { credentials: 'same-origin' }).catch(() => {})
  }
}

async function request(method, path, { body, headers = {}, signal } = {}) {
  if (method !== 'GET') {
    // The server hands out the token in a readable cookie. Fetch it once if it is missing.
    if (!csrfToken()) await send('/api/v1/auth/csrf', { credentials: 'same-origin' })
    headers = { ...headers, 'X-XSRF-TOKEN': csrfToken() ?? '' }
  }
  if (body !== undefined) headers = { ...headers, 'Content-Type': 'application/json' }
  let response
  try {
    response = await send('/api/v1' + path, {
      method,
      headers,
      signal,
      credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (cause) {
    if (cause.name === 'AbortError') throw cause
    throw new ApiError(0, { detail: 'The server cannot be reached. Check your connection.', code: 'NETWORK' })
  }
  const text = await response.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    // A proxy error page is not JSON. The status still tells us it failed.
  }
  if (!response.ok) throw new ApiError(response.status, data)
  return data
}

export const api = {
  get: (path, options) => request('GET', path, options),
  post: (path, body, options) => request('POST', path, { ...options, body }),
  delete: (path, options) => request('DELETE', path, options),
}

/** Builds a query string and leaves out empty values. */
export function query(params) {
  const entries = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  return entries.length ? '?' + new URLSearchParams(entries) : ''
}
