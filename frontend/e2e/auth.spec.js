import { expect, test } from '@playwright/test'
import { PASSWORD, signUp } from './helpers.js'

test('sign up, stay logged in after a reload, log out, log in', async ({ page, context }) => {
  const username = await signUp(page)
  await page.reload()
  await expect(page.getByTestId('balance')).toHaveText('10,000.00 credits')

  const session = (await context.cookies()).find((c) => c.name === 'PM_SESSION')
  expect(session).toMatchObject({ httpOnly: true, secure: true, sameSite: 'Lax' })

  await page.getByRole('button', { name: 'Log out' }).click()
  await page.getByRole('link', { name: 'Log in' }).click()
  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill('wrong password')
  await page.getByRole('button', { name: 'Log in' }).click()
  await expect(page.getByRole('alert')).toHaveText('The username or password is wrong.')
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Log in' }).click()
  await expect(page.getByTestId('balance')).toBeVisible()
})

test('markets load, and search narrows them down', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('article').first()).toBeVisible()
  await page.getByRole('searchbox').fill('zzzz-no-such-market')
  await expect(page.getByText('No open markets match this search.')).toBeVisible()
})
