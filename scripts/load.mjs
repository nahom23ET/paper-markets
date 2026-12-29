// Load test for a local server: node scripts/load.mjs [seconds] [users]
// It needs high rate limits, see docs/load-test.md. Never point it at the exchanges or the live site.
import { Client, BASE } from './client.mjs'

if (!/^http:\/\/(localhost|127\.0\.0\.1)(:|$)/.test(BASE)) throw new Error('Local servers only')
const seconds = Number(process.argv[2] ?? 40)
const users = Number(process.argv[3] ?? 50)
const samples = {}
const pick = (list) => list[Math.floor(Math.random() * list.length)]

async function timed(name, call) {
  const start = performance.now()
  const { status } = await call()
  const entry = (samples[name] ??= { times: [], statuses: {} })
  entry.times.push(performance.now() - start)
  entry.statuses[status] = (entry.statuses[status] ?? 0) + 1
}

const clients = []
for (let i = 0; i < users; i += 5) clients.push(...(await Promise.all(Array.from({ length: 5 }, () => Client.signUp('load')))))
const guest = clients[0]
const markets = (await guest.call('GET', '/markets?size=60')).data.items
// Few books, because each one is a request to a real exchange every two seconds.
const watched = markets.slice(0, 3)
const practice = (await guest.call('GET', '/practice/markets?size=5')).data.items

async function user(client, until) {
  while (performance.now() < until) {
    const dice = Math.random()
    if (dice < 0.3) await timed('GET markets', () => client.call('GET', '/markets?size=24&page=' + Math.floor(Math.random() * 20)))
    else if (dice < 0.4) await timed('GET markets search', () => client.call('GET', '/markets?q=' + pick(['win', 'bitcoin', 'fed', 'rain'])))
    else if (dice < 0.55) await timed('GET book', () => client.call('GET', `/markets/${pick(watched).id}/book`))
    else if (dice < 0.65) await timed('GET portfolio', () => client.call('GET', '/portfolio'))
    else if (dice < 0.75) await timed('GET leaderboard', () => client.call('GET', '/leaderboard'))
    else {
      const order = {
        practiceMarketId: pick(practice).id, outcome: pick(['YES', 'NO']), side: 'BUY',
        price: (40 + Math.floor(Math.random() * 21)) / 100, quantity: 1 + Math.floor(Math.random() * 5),
      }
      await timed('POST practice order', () => client.call('POST', '/practice/orders', order, { 'Idempotency-Key': crypto.randomUUID() }))
    }
  }
}

const start = performance.now()
await Promise.all(clients.map((c) => user(c, start + seconds * 1000)))
const elapsed = (performance.now() - start) / 1000
let total = 0
const rows = Object.entries(samples).map(([name, { times, statuses }]) => {
  times.sort((a, b) => a - b)
  total += times.length
  const at = (q) => Math.round(times[Math.floor(q * (times.length - 1))])
  return { name, requests: times.length, 'p50 ms': at(0.5), 'p95 ms': at(0.95), 'p99 ms': at(0.99), statuses: JSON.stringify(statuses) }
})
console.table(rows)
console.log(`${users} users, ${total} requests in ${elapsed.toFixed(0)} s: ${(total / elapsed).toFixed(0)} per second`)
