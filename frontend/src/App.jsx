import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { BrowserRouter, Route, Routes } from 'react-router'
import Layout from './components/Layout.jsx'
import MarketsPage from './pages/MarketsPage.jsx'
import NotFoundPage from './pages/NotFoundPage.jsx'

const createClient = () =>
  new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 10_000,
        // Asking again only helps when the server or the network had a hiccup.
        retry: (count, error) => count < 2 && (error.status === 0 || error.status >= 500),
      },
    },
  })

export default function App() {
  const [client] = useState(createClient)
  return (
    <QueryClientProvider client={client}>
      <BrowserRouter>
        <Routes>
          <Route element={<Layout />}>
            <Route index element={<MarketsPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Routes>
      </BrowserRouter>
    </QueryClientProvider>
  )
}
