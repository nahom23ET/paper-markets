// Takes a screenshot: node scripts/shot.mjs <path without the first slash> <file.png> [width]
import { createRequire } from 'node:module'
const { chromium } = createRequire(new URL('../frontend/package.json', import.meta.url))('@playwright/test')
const [path, file, width = '1280'] = process.argv.slice(2)
const browser = await chromium.launch()
const page = await browser.newPage({ viewport: { width: Number(width), height: 900 }, deviceScaleFactor: 1.5 })
// SESSION=<PM_SESSION cookie value> takes the picture as a logged-in user.
if (process.env.SESSION) {
  await page.context().addCookies([{ name: 'PM_SESSION', value: process.env.SESSION, url: 'http://localhost:5173' }])
}
await page.goto('http://localhost:5173/' + path)
await page.waitForTimeout(3500)
await page.screenshot({ path: file })
await browser.close()
