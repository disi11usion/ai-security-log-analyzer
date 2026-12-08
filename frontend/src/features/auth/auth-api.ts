import { queryOptions } from '@tanstack/react-query'
import { HttpError, postWithCsrf, requestApi } from '../../shared/api/http-client'

type CurrentUser = { username: string; roles: string[] }

export const currentUserQuery = queryOptions({
  queryKey: ['auth', 'me'],
  queryFn: async ({ signal }): Promise<CurrentUser | null> => {
    try {
      return await requestApi<CurrentUser>('/auth/me', { signal })
    } catch (error) {
      if (error instanceof HttpError && error.status === 401) return null
      throw error
    }
  },
})

export function login(username: string, password: string) {
  return postWithCsrf<void>('/auth/login', { body: new URLSearchParams({ username, password }) })
}

export function logout() {
  return postWithCsrf<void>('/auth/logout')
}
