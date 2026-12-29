import { expect, test } from '@playwright/test'
import { signUp } from './helpers.js'

async function placeOrder(page, outcome, price, shares) {
  await page.getByRole('group', { name: 'Outcome' }).getByRole('button').nth(outcome === 'YES' ? 0 : 1).click()
  await page.getByLabel('Price').fill(price)
  await page.getByLabel('Shares').fill(shares)
  await page.getByRole('button', { name: /^Buy .+ at/ }).click()
}

test('two users create pairs together, and the rest can be cancelled', async ({ browser }) => {
  const [alice, bob] = await Promise.all([1, 2].map(async () => (await browser.newContext()).newPage()))
  await Promise.all([signUp(alice), signUp(bob)])
  // Bots always leave room for a better price between their best bid and ask. Meet there.
  const { items } = await (await alice.request.get('/api/v1/practice/markets?size=60')).json()
  const cents = (value) => Math.round(value * 100)
  const market = items.findLast((m) => m.bestBid == null || m.bestAsk == null || cents(m.bestAsk) - cents(m.bestBid) > 1)
  const price = market.bestAsk != null ? cents(market.bestAsk) - 1 : market.bestBid != null ? cents(market.bestBid) + 1 : 50
  await alice.goto('/practice/' + market.id)
  await expect(alice.getByRole('heading', { name: 'Limit order' })).toBeVisible()
  await placeOrder(alice, 'YES', (price / 100).toFixed(2), '30')
  await expect(alice.getByRole('status').filter({ hasText: 'filled' })).toBeVisible()

  await bob.goto(alice.url())
  await placeOrder(bob, 'NO', ((100 - price) / 100).toFixed(2), '20')
  await expect(bob.getByRole('status').filter({ hasText: '20 of 20' })).toBeVisible()
  await expect(alice.getByRole('region', { name: 'Recent trades' }).getByText('New pair').first()).toBeVisible()
  await expect(alice.getByRole('region', { name: 'My orders here' })).toContainText('20 / 30')
  if (process.env.SHOTS) await alice.screenshot({ path: process.env.SHOTS + '/practice.png', fullPage: true })
  await alice.getByRole('button', { name: /^Cancel order/ }).click()
  await expect(alice.getByRole('region', { name: 'My orders here' })).toContainText('Cancelled')
})
