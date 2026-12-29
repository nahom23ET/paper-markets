import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { BrowserRouter, Route, Routes } from 'react-router'
import Layout from './components/Layout.jsx'
import RequireLogin from './components/RequireLogin.jsx'
import { ME } from './lib/auth.js'
import AnalyticsPage from './pages/AnalyticsPage.jsx'
import AuthPage from './pages/AuthPage.jsx'
import LeaderboardPage from './pages/LeaderboardPage.jsx'
import MarketPage from './pages/MarketPage.jsx'
import MarketsPage from './pages/MarketsPage.jsx'
import NotFoundPage from './pages/NotFoundPage.jsx'
import PortfolioPage from './pages/PortfolioPage.jsx'
import PracticeMarketPage from './pages/PracticeMarketPage.jsx'
import PracticePage from './pages/PracticePage.jsx'

function createClient() {
  // The login can end in another tab or on the server. Then every page has to notice.
  const onError = (error) => {
    if (error.code === 'UNAUTHENTICATED') client.setQueryData(ME, null)
  }
  const client = new QueryClient({
    queryCache: new QueryCache({ onError }),
    mutationCache: new MutationCache({ onError }),
    defaultOptions: {
      queries: {
        staleTime: 10_000,
        // Asking again only helps when the server or the network had a hiccup.
        retry: (count, error) => count < 2 && (error.status === 0 || error.status === 429 || error.status >= 500),
      },
    },
  })
  return client
}

export default function App() {
  const [client] = useState(createClient)
  return (
    <QueryClientProvider client={client}>
      <BrowserRouter>
        <Routes>
          <Route element={<Layout />}>
            <Route index element={<MarketsPage />} />
            <Route path="markets/:id" element={<MarketPage />} />
            <Route path="leaderboard" element={<LeaderboardPage />} />
            <Route path="practice" element={<PracticePage />} />
            <Route path="practice/:id" element={<PracticeMarketPage />} />
            <Route path="login" element={<AuthPage key="login" mode="login" />} />
            <Route path="signup" element={<AuthPage key="signup" mode="signup" />} />
            <Route element={<RequireLogin />}>
              <Route path="portfolio" element={<PortfolioPage />} />
              <Route path="analytics" element={<AnalyticsPage />} />
            </Route>
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </QueryClientProvider>
  )
}
