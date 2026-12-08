import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { currentUserQuery } from '../features/auth/auth-api'
import { HttpError } from '../shared/api/http-client'

function handleUnauthorized(error: unknown) {
  if (error instanceof HttpError && error.status === 401) clearSession()
}

export const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: false } },
  queryCache: new QueryCache({ onError: handleUnauthorized }),
  mutationCache: new MutationCache({ onError: handleUnauthorized }),
})

export function clearSession() {
  void queryClient.cancelQueries({ queryKey: currentUserQuery.queryKey })
  queryClient.setQueryData(currentUserQuery.queryKey, null)
  queryClient.removeQueries({ predicate: query => query.queryKey[0] !== 'auth' })
}
