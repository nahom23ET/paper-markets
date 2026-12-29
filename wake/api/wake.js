import { handleSchedule } from '@vercel/schedules'

/** Wakes the server a few times a day, so results are paid out even when nobody visits. */
export const POST = handleSchedule(async () => {
  const response = await fetch(new URL('/internal/wake', process.env.BACKEND_INTERNAL_URL), { method: 'POST' })
  if (!response.ok) throw new Error(`The server answered with ${response.status}`)
})
