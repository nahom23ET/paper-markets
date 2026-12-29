import { expect, test } from '@playwright/test'
import { openTradableMarket, signUp } from './helpers.js'

test('buy shares on a real market, then sell them', async ({ page }) => {
  await signUp(page)
  await openTradableMarket(page)
  await expect(page.getByRole('figure', { name: /price history/i })).toBeVisible()
  await expect(page.getByTestId('bid').first()).toBeVisible()

  await page.getByLabel('Shares').fill('5')
  await page.getByRole('button', { name: /^Buy .+/ }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Bought 5' })).toBeVisible()
  await expect(page.getByTestId('balance')).not.toHaveText('10,000.00 credits')

  await page.getByRole('button', { name: 'Sell', exact: true }).click()
  await page.getByRole('button', { name: 'Sell all 5' }).click()
  await page.getByRole('button', { name: /^Sell (?!all)./ }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Sold 5' })).toBeVisible()
})
