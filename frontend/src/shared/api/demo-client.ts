import { postWithCsrf, requestApi } from './http-client'

export function request<T>(path: string, init?: RequestInit): Promise<T> {
  const endpoint = '/demo' + path
  return init?.method === 'POST' ? postWithCsrf<T>(endpoint, init) : requestApi<T>(endpoint, init)
}
