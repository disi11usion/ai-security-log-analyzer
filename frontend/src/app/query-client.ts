import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { currentUserQuery } from '../features/auth/auth-api'
import { HttpError } from '../shared/api/http-client'

let identity = ''
let epoch = 0
export const sessionEpoch = () => epoch

function handleUnauthorized(error: unknown) {
  if (error instanceof HttpError && error.status === 401) clearSession()
}

export const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: false } },
  queryCache: new QueryCache({ onError: handleUnauthorized }),
  mutationCache: new MutationCache({ onError: handleUnauthorized }),
})

// /auth/me may also return null or a different user on focus after a cookie change.
queryClient.getQueryCache().subscribe(event => {
  if (event.type !== 'updated' || event.action.type !== 'success' || event.query.queryKey[0] !== 'auth') return
  const next = JSON.stringify(event.query.state.data)
  if (identity === next) return
  identity = next
  epoch++
  queryClient.removeQueries({ predicate: query => query.queryKey[0] !== 'auth' })
  queryClient.getMutationCache().clear()
})

export function clearSession() {
  void queryClient.cancelQueries({ queryKey: currentUserQuery.queryKey })
  queryClient.setQueryData(currentUserQuery.queryKey, null)
}
