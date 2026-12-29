import { Navigate, Outlet, useLocation } from 'react-router'
import { useMe } from '../lib/auth.js'
import { ErrorNote, Loading } from './ui.jsx'

/** Pages below this need a login. The server checks every request as well. */
export default function RequireLogin() {
  const me = useMe()
  const location = useLocation()
  if (me.isPending) return <Loading />
  if (me.isError) return <ErrorNote error={me.error} onRetry={me.refetch} />
  if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  return <Outlet />
}
