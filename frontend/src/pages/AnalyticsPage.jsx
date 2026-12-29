import { useQuery } from '@tanstack/react-query'
import { lazy, Suspense } from 'react'
import { Table, Td, Th } from '../components/Table.jsx'
import { Empty, ErrorNote, Loading, PageTitle, Panel, Stat } from '../components/ui.jsx'
import { api } from '../lib/api.js'
import { formatChance, formatPrice } from '../lib/format.js'

const CalibrationChart = lazy(() => import('../components/CalibrationChart.jsx'))

export default function AnalyticsPage() {
  const result = useQuery({
    queryKey: ['mine', 'analytics'],
    queryFn: ({ signal }) => api.get('/analytics', { signal }),
  })
  if (result.isPending) return <Loading />
  if (result.isError) return <ErrorNote error={result.error} onRetry={result.refetch} />
  const a = result.data
  return (
    <div className="space-y-6">
      <PageTitle title="Analytics">How often you were right, and whether you paid a fair price for it.</PageTitle>
      <dl className="grid gap-4 sm:grid-cols-3">
        <Stat label="Win rate" value={formatChance(a.winRate)} hint={`${a.wins} of ${a.closedPositions} closed positions made a profit`} />
        <Stat label="Brier score" value={a.brierScore == null ? '-' : a.brierScore.toFixed(3)} hint="0 is perfect. Always paying 0.50 scores 0.250." />
        <Stat label="Resolved positions" value={a.forecasts} hint="Used for the calibration below" />
      </dl>
      <Panel title="Calibration">
        <p className="text-muted mb-6 max-w-3xl text-[15px] leading-relaxed">
          A price of 0.70 says something is 70% likely. If you pay about 0.70 many times, about 70% of those should come true.
          The dashed line is that perfect match. Dots above it mean things came true more often than you paid for. Dots below mean you overpaid.
        </p>
        {a.calibration.length === 0 ? (
          <Empty>This fills up once markets you bought are resolved.</Empty>
        ) : (
          <div className="grid items-start gap-6 lg:grid-cols-2">
            <Suspense fallback={<Loading label="Loading chart" />}>
              <CalibrationChart bins={a.calibration} />
            </Suspense>
            <Table label="Calibration">
              <thead>
                <tr><Th>Price range</Th><Th right>Positions</Th><Th right>Avg. price</Th><Th right>Came true</Th></tr>
              </thead>
              <tbody>
                {a.calibration.map((bin) => (
                  <tr key={bin.from}>
                    <Td>{formatPrice(bin.from)} to {formatPrice(bin.to)}</Td>
                    <Td right>{bin.forecasts}</Td>
                    <Td right>{formatPrice(bin.averageEntryPrice)}</Td>
                    <Td right>{formatChance(bin.averageResult)}</Td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </div>
        )}
      </Panel>
    </div>
  )
}
