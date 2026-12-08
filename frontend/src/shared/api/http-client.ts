export class HttpError extends Error {
  constructor(public readonly status: number) {
    super({
      401: '会话已失效，请重新登录。',
      403: '当前请求未获授权，请刷新后重试。',
      404: '未找到该资源，请刷新列表。',
      413: '日志文本最多 100 行、64 KiB。',
    }[status] ?? (status >= 500
      ? '后端暂不可用，请检查 Spring Boot 和数据库。'
      : `请求失败（HTTP ${status}），请重试。`))
  }
}

export async function requestApi<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api/v1' + path, { ...init, credentials: 'same-origin' })
  } catch (error) {
    if (init?.signal?.aborted) throw error
    throw new Error('无法连接后端，请确认 Spring Boot 已启动。')
  }
  if (!response.ok) throw new HttpError(response.status)
  return (response.status === 204 ? undefined : await response.json()) as T
}

export async function postWithCsrf<T>(path: string, init?: RequestInit): Promise<T> {
  const { headerName, token } = await requestApi<{ headerName: string; token: string }>('/auth/csrf', {
    signal: init?.signal,
  })
  const headers = new Headers(init?.headers)
  headers.set(headerName, token)
  return requestApi<T>(path, { ...init, headers, method: 'POST' })
}
