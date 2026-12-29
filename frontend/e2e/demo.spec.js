import { expect, test } from '@playwright/test'

test('the demo opens a filled portfolio and analytics without signing up', async ({ page }) => {
  await page.goto('/login')
  await page.getByRole('button', { name: /Try the demo/ }).click()
  await expect(page.getByText('This is your own demo account.')).toBeVisible({ timeout: 45_000 })
  await expect(page.getByRole('figure', { name: /^Account value over time/ })).toBeVisible()
  await expect(page.getByRole('region', { name: 'Trade history' }).getByRole('row').nth(1)).toBeVisible()
  await page.getByRole('link', { name: 'Analytics' }).click()
  await expect(page.getByText('Win rate')).toBeVisible()
  await page.getByRole('button', { name: 'Log out' }).click()
  await expect(page.getByRole('link', { name: 'Log in' })).toBeVisible()
})
