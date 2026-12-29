import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Table, Td, Th } from '../components/Table.jsx'
import { Empty, ErrorNote, Loading, Pager, Panel } from '../components/ui.jsx'
import { api, query } from '../lib/api.js'
import { useMe } from '../lib/auth.js'
import { formatCredits, formatSigned, profitClass } from '../lib/format.js'

export default function LeaderboardPage() {
  const [page, setPage] = useState(0)
  const me = useMe()
  const result = useQuery({
    queryKey: ['leaderboard', page],
    queryFn: ({ signal }) => api.get('/leaderboard' + query({ page, size: 25 }), { signal }),
    placeholderData: keepPreviousData,
    refetchInterval: 30_000,
  })
  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="text-xl font-bold">Leaderboard</h1>
        <p className="text-muted mt-1 text-sm">Cash plus open positions at the price they could be sold for now. Everyone started with 10,000 credits.</p>
      </div>
      <Panel>
        {result.isPending && <Loading />}
        {result.isError && <ErrorNote error={result.error} onRetry={result.refetch} />}
        {result.isSuccess && result.data.items.length === 0 && <Empty>Nobody has traded yet. Be the first.</Empty>}
        {result.data?.items.length > 0 && (
          <Table label="Leaderboard">
            <thead>
              <tr><Th>Rank</Th><Th>Trader</Th><Th right>Account value</Th><Th right>Profit</Th></tr>
            </thead>
            <tbody>
              {result.data.items.map((entry) => {
                const mine = entry.username === me.data?.username
                return (
                  <tr key={entry.username} className={mine ? 'bg-brand/15' : ''}>
                    <Td>{entry.rank}</Td>
                    <Td><span className="font-medium">{entry.username}</span>{mine && <>{' '}<span className="text-muted">(you)</span></>}</Td>
                    <Td right>{formatCredits(entry.accountValue)}</Td>
                    <Td right><span className={profitClass(entry.profit)}>{formatSigned(entry.profit)}</span></Td>
                  </tr>
                )
              })}
            </tbody>
          </Table>
        )}
        {result.isSuccess && <Pager page={page} totalPages={result.data.totalPages} onPage={setPage} />}
      </Panel>
    </div>
  )
}
