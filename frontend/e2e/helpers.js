import { expect } from '@playwright/test'

export const PASSWORD = 'correct horse battery'

/** Creates a fresh user through the UI and returns the name. */
export async function signUp(page) {
  const username = 'e2e_' + Math.random().toString(36).slice(2, 12)
  await page.goto('/signup')
  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Sign up' }).click()
  await expect(page.getByTestId('balance')).toHaveText('10,000.00 credits')
  return username
}

/** Opens a busy real market whose price is far from 0 and 1, so both sides can trade. */
export async function openTradableMarket(page) {
  const response = await page.request.get('/api/v1/markets?size=60&source=POLYMARKET')
  const { items } = await response.json()
  const market = items.find((m) => m.yesBid > 0.1 && m.yesAsk < 0.9 && m.yesAsk - m.yesBid < 0.05)
  await page.goto('/markets/' + market.id)
  await expect(page.getByRole('heading', { level: 1, name: market.title })).toBeVisible()
  return market
}
