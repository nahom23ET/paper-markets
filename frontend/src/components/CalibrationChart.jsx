import { CartesianGrid, ReferenceLine, ResponsiveContainer, Scatter, ScatterChart, Tooltip, XAxis, YAxis, ZAxis } from 'recharts'
import { formatChance } from '../lib/format.js'

const axis = {
  type: 'number', domain: [0, 1], ticks: [0, 0.25, 0.5, 0.75, 1], tickFormatter: (v) => Math.round(v * 100) + '%',
  stroke: 'var(--color-line)', tick: { fill: 'var(--color-muted)', fontSize: 12 }, tickLine: false,
}
const title = { fill: 'var(--color-muted)', fontSize: 12 }

function BinTooltip({ active, payload }) {
  if (!active || !payload?.length) return null
  const bin = payload[0].payload
  return (
    <div className="bg-raised border-line rounded-lg border px-3 py-2 text-sm">
      <div className="font-semibold">Came true {formatChance(bin.averageResult)}</div>
      <div className="text-muted text-xs">
        Average price {formatChance(bin.averageEntryPrice)} · {bin.forecasts} {bin.forecasts === 1 ? 'position' : 'positions'}
      </div>
    </div>
  )
}

/** Dots on the dashed line mean the prices paid matched how often things happened. */
export default function CalibrationChart({ bins }) {
  return (
    <figure aria-label="Entry price compared with result" className="h-80">
      <ResponsiveContainer width="100%" height="100%">
        <ScatterChart margin={{ top: 12, right: 12, bottom: 20, left: 4 }}>
          <CartesianGrid stroke="var(--color-line)" />
          <XAxis dataKey="averageEntryPrice" {...axis} label={{ value: 'Price you paid', position: 'bottom', offset: 2, ...title }} />
          <YAxis dataKey="averageResult" width={48} {...axis} label={{ value: 'Came true', angle: -90, position: 'insideLeft', offset: 4, ...title }} />
          <ZAxis dataKey="forecasts" range={[80, 400]} />
          <ReferenceLine segment={[{ x: 0, y: 0 }, { x: 1, y: 1 }]} stroke="var(--color-muted)" strokeWidth={1.5} strokeDasharray="6 4"
            label={{ value: 'Perfect calibration', position: 'insideBottomRight', ...title }} />
          <Tooltip content={<BinTooltip />} cursor={false} />
          <Scatter data={bins} fill="var(--color-brand)" stroke="var(--color-panel)" strokeWidth={2} isAnimationActive={false} />
        </ScatterChart>
      </ResponsiveContainer>
    </figure>
  )
}
