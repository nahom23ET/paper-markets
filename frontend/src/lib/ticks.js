const DAY = 86_400_000

export function labelTime(time, span) {
  const options = span <= 2 * DAY ? { hour: 'numeric', minute: '2-digit' } : { month: 'short', day: 'numeric' }
  return new Date(time).toLocaleString('en-US', options)
}

/** Up to five evenly spaced times, without showing the same label twice. */
export function timeTicks(points, span) {
  const start = points[0].time
  const times = [0.1, 0.3, 0.5, 0.7, 0.9].map((part) => start + span * part)
  return times.filter((time, i) => i === 0 || labelTime(time, span) !== labelTime(times[i - 1], span))
}

/** Round steps (1, 2 or 5 times a power of ten) that contain all values, about four of them. */
export function valueTicks(values) {
  const [min, max] = [Math.min(...values), Math.max(...values)]
  const rough = Math.max((max - min) / 3, 1)
  const power = 10 ** Math.floor(Math.log10(rough))
  const step = [1, 2, 5, 10].map((n) => n * power).find((s) => s >= rough)
  const first = Math.floor(min / step)
  const last = Math.max(Math.ceil(max / step), first + 1)
  return Array.from({ length: last - first + 1 }, (_, i) => (first + i) * step)
}
