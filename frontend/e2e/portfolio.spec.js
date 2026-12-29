import { expect, test } from '@playwright/test'
import { openTradableMarket, signUp } from './helpers.js'

test('a purchase shows up in the portfolio and the history', async ({ page }) => {
  await signUp(page)
  const market = await openTradableMarket(page)
  await page.getByLabel('Shares').fill('12')
  await page.getByRole('button', { name: /^Buy .+/ }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Bought 12' })).toBeVisible()

  await page.getByRole('link', { name: 'Portfolio' }).click()
  const positions = page.getByRole('region', { name: 'Open positions' })
  await expect(positions.getByRole('link', { name: market.title })).toBeVisible()
  await expect(positions.getByRole('cell', { name: '12', exact: true })).toBeVisible()
  await expect(page.getByRole('region', { name: 'Trade history' }).getByRole('row')).toHaveCount(2)
  if (process.env.SHOTS) await page.screenshot({ path: process.env.SHOTS + '/portfolio.png' })
})
