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
