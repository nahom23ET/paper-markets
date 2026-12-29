import { Area, AreaChart, CartesianGrid, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { formatCredits, formatDateTime } from '../lib/format.js'
import { labelTime, timeTicks, valueTicks } from '../lib/ticks.js'

const START = 10_000
const axis = { stroke: 'var(--color-line)', tick: { fill: 'var(--color-muted)', fontSize: 12 }, tickLine: false }

function ValueTooltip({ active, payload }) {
  if (!active || !payload?.length) return null
  const { time, value } = payload[0].payload
  return (
    <div className="bg-raised border-line rounded-lg border px-3 py-2 text-sm">
      <div className="font-semibold tabular-nums">{formatCredits(value)} credits</div>
      <div className="text-muted text-xs">{formatDateTime(time)}</div>
    </div>
  )
}

/** Account value over time, with a dashed line at the credits everybody starts with. */
export default function AccountChart({ points }) {
  const data = points.map((p) => ({ time: new Date(p.at).getTime(), value: p.value }))
  const span = data.at(-1).time - data[0].time
  const ticks = valueTicks([START, ...data.map((p) => p.value)])
  return (
    <figure aria-label={`Account value over time. It is ${formatCredits(data.at(-1).value)} credits now.`} className="grid h-56 sm:h-72 *:min-w-0">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 8, right: 0, bottom: 0, left: 0 }}>
          <CartesianGrid vertical={false} stroke="var(--color-line)" />
          <XAxis dataKey="time" type="number" scale="time" domain={['dataMin', 'dataMax']} ticks={timeTicks(data, span)}
            tickFormatter={(time) => labelTime(time, span)} {...axis} />
          <YAxis orientation="right" width={56} domain={[ticks[0], ticks.at(-1)]} ticks={ticks}
            tickFormatter={(value) => value.toLocaleString('en-US')} {...axis} axisLine={false} />
          <ReferenceLine y={START} stroke="var(--color-muted)" strokeDasharray="4 4" />
          <Tooltip content={<ValueTooltip />} cursor={{ stroke: 'var(--color-muted)' }} />
          <Area dataKey="value" stroke="var(--color-brand)" strokeWidth={2.5} fill="var(--color-brand)" fillOpacity={0.12}
            baseValue="dataMin" isAnimationActive={false} dot={false} activeDot={{ r: 5, stroke: 'var(--color-panel)', strokeWidth: 2 }} />
        </AreaChart>
      </ResponsiveContainer>
    </figure>
  )
}
