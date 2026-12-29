// A small API client for local checks: it keeps cookies and sends the CSRF header.
import { randomUUID } from 'node:crypto'

export const BASE = process.env.BASE_URL ?? 'http://localhost:8080'

export class Client {
  cookies = {}

  async call(method, path, body, headers = {}) {
    if (method !== 'GET' && !this.cookies['XSRF-TOKEN']) await this.call('GET', '/auth/csrf')
    const response = await fetch(BASE + '/api/v1' + path, {
      method,
      headers: {
        'Content-Type': 'application/json',
        Cookie: Object.entries(this.cookies).map(([k, v]) => k + '=' + v).join('; '),
        'X-XSRF-TOKEN': this.cookies['XSRF-TOKEN'] ?? '',
        ...headers,
      },
      body: body && JSON.stringify(body),
    })
    for (const line of response.headers.getSetCookie()) {
      const [, name, value] = line.match(/^([^=]+)=([^;]*)/)
      if (value) this.cookies[name] = value
      else delete this.cookies[name]
    }
    const text = await response.text()
    return { status: response.status, data: text ? JSON.parse(text) : null }
  }

  static async signUp(prefix = 'dev') {
    const client = new Client()
    client.username = prefix + '_' + randomUUID().slice(0, 10).replace('-', '')
    const { status, data } = await client.call('POST', '/auth/signup', {
      username: client.username,
      password: 'correct horse battery',
    })
    if (status !== 201) throw new Error('Sign up failed: ' + JSON.stringify(data))
    return client
  }

  trade(order, key = randomUUID()) {
    return this.call('POST', '/trades', order, { 'Idempotency-Key': key })
  }
}
