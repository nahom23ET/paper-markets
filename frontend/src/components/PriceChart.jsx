import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../lib/api.js'
import { formatChance, formatDateTime } from '../lib/format.js'
import { Empty, ErrorNote, Loading } from './ui.jsx'

const RANGES = [['DAY', '1D'], ['WEEK', '1W'], ['MONTH', '1M'], ['ALL', 'All']]
const axis = { stroke: 'var(--color-line)', tick: { fill: 'var(--color-muted)', fontSize: 12 }, tickLine: false }

/** Clean percentage steps around the data, about four of them. */
function priceTicks(points) {
  const prices = points.map((p) => p.price)
  const [min, max] = [Math.min(...prices), Math.max(...prices)]
  const step = [0.01, 0.02, 0.05, 0.1].find((s) => (max - min) / s <= 3) ?? 0.25
  const first = Math.floor(min / step)
  const last = Math.max(Math.ceil(max / step), first + 1)
  return Array.from({ length: last - first + 1 }, (_, i) => (first + i) * step)
}

function shortDate(time, range) {
  const options = range === 'DAY' ? { hour: 'numeric' } : { month: 'short', day: 'numeric' }
  return new Date(time).toLocaleString('en-US', options)
}

/** Up to five evenly spaced times, without showing the same label twice. */
function timeTicks(points, range) {
  const [start, end] = [points[0].time, points.at(-1).time]
  const times = [0.1, 0.3, 0.5, 0.7, 0.9].map((part) => start + (end - start) * part)
  return times.filter((time, i) => i === 0 || shortDate(time, range) !== shortDate(times[i - 1], range))
}

function PointTooltip({ active, payload }) {
  if (!active || !payload?.length) return null
  const point = payload[0].payload
  return (
    <div className="bg-raised border-line rounded-lg border px-3 py-2 text-sm">
      <div className="font-semibold">{(point.price * 100).toFixed(1)}%</div>
      <div className="text-muted text-xs">{formatDateTime(point.time)}</div>
    </div>
  )
}

export default function PriceChart({ marketId, label }) {
  const [range, setRange] = useState('WEEK')
  const history = useQuery({
    queryKey: ['history', marketId, range],
    queryFn: ({ signal }) => api.get(`/markets/${marketId}/history?range=${range}`, { signal }),
    staleTime: 60_000,
    refetchInterval: 60_000,
  })
  const points = (history.data ?? []).map((p) => ({ time: new Date(p.at).getTime(), price: p.price }))
  const last = points.at(-1)
  const ticks = points.length >= 2 ? priceTicks(points) : []

  return (
    <div>
      <div className="mb-3 flex items-center justify-between gap-3">
        <h2 className="min-w-0 truncate text-lg font-semibold tracking-tight">Chance of {label}</h2>
        <div role="group" aria-label="Time range" className="flex gap-1">
          {RANGES.map(([value, text]) => (
            <button key={value} type="button" aria-pressed={range === value} onClick={() => setRange(value)}
              className={'min-h-9 min-w-10 rounded-lg px-2 text-sm font-semibold transition-colors ' + (range === value ? 'bg-raised text-text' : 'text-muted hover:text-text')}>
              {text}
            </button>
          ))}
        </div>
      </div>
      <div className="grid h-64 sm:h-80 *:min-w-0">
        {history.isPending && <Loading label="Loading prices" />}
        {history.isError && <ErrorNote error={history.error} onRetry={history.refetch} />}
        {history.isSuccess && points.length < 2 && <Empty>There is not enough price history for this range.</Empty>}
        {points.length >= 2 && (
          <figure aria-label={`Price history. The latest chance is ${formatChance(last.price)}.`}>
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={points} margin={{ top: 8, right: 0, bottom: 0, left: 0 }}>
                <CartesianGrid vertical={false} stroke="var(--color-line)" />
                <XAxis dataKey="time" type="number" scale="time" domain={['dataMin', 'dataMax']} ticks={timeTicks(points, range)}
                  tickFormatter={(t) => shortDate(t, range)} {...axis} />
                <YAxis orientation="right" width={44} domain={[ticks[0], ticks.at(-1)]} ticks={ticks}
                  tickFormatter={(p) => Math.round(p * 100) + '%'} {...axis} axisLine={false} />
                <Tooltip content={<PointTooltip />} cursor={{ stroke: 'var(--color-muted)' }} />
                <Area type="stepAfter" dataKey="price" stroke="var(--color-brand)" strokeWidth={2.5} fill="var(--color-brand)"
                  fillOpacity={0.12} isAnimationActive={false} dot={false}
                  activeDot={{ r: 5, stroke: 'var(--color-panel)', strokeWidth: 2 }} />
              </AreaChart>
            </ResponsiveContainer>
          </figure>
        )}
      </div>
    </div>
  )
}
