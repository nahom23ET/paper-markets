import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { useNewestVersion } from './version.js'

const html = (name) => `<html><head><script type="module" src="/assets/${name}.js"></script></head></html>`
let script

beforeEach(() => {
  script = document.createElement('script')
  script.type = 'module'
  script.setAttribute('src', '/assets/index-old.js')
  document.head.append(script)
})
afterEach(() => {
  script.remove()
  vi.unstubAllGlobals()
})

function Page({ reload }) {
  useNewestVersion(reload)
  return <><input aria-label="Shares" /><Link to="/other">Other page</Link></>
}

function open(answer) {
  const reload = vi.fn()
  const fetch = vi.fn(answer)
  vi.stubGlobal('fetch', fetch)
  render(<MemoryRouter><Page reload={reload} /></MemoryRouter>)
  return { reload, fetch }
}
const comeBack = () => document.dispatchEvent(new Event('visibilitychange'))
const settled = () => new Promise((resolve) => setTimeout(resolve, 20))

test('a tab from before a release loads the new one when somebody comes back to it', async () => {
  const { reload } = open(async () => new Response(html('index-new')))
  comeBack()
  await waitFor(() => expect(reload).toHaveBeenCalledOnce())
})

test('nothing happens when the version is the same or the site cannot be reached', async () => {
  let answer = async () => new Response(html('index-old'))
  const { reload, fetch } = open(() => answer())
  comeBack()
  await settled()
  answer = async () => { throw new TypeError('network') }
  comeBack()
  await settled()
  await userEvent.click(screen.getByText('Other page'))
  expect(fetch).toHaveBeenCalledTimes(2)
  expect(reload).not.toHaveBeenCalled()
})

test('somebody who is typing is not interrupted, and gets the new version on the next page', async () => {
  const { reload } = open(async () => new Response(html('index-new')))
  await userEvent.type(screen.getByLabelText('Shares'), '25')
  comeBack()
  await settled()
  expect(reload).not.toHaveBeenCalled()
  await userEvent.click(screen.getByText('Other page'))
  await waitFor(() => expect(reload).toHaveBeenCalledOnce())
})
