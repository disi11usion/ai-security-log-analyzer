export class NetworkError extends Error {}

export class HttpError extends Error {
  constructor(public readonly status: number, detail?: string) {
    super(detail ?? ({
      401: '会话已失效，请重新登录。',
      403: '当前请求未获授权，请刷新后重试。',
      404: '未找到该资源，请刷新列表。',
      413: '日志文本最多 100 行、64 KiB。',
    }[status] ?? (status >= 500
      ? '后端暂不可用，请检查 Spring Boot 和数据库。'
      : `请求失败（HTTP ${status}），请重试。`)))
  }
}

export async function requestApi<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api/v1' + path, { ...init, credentials: 'same-origin' })
  } catch (error) {
    if (init?.signal?.aborted) throw error
    throw new NetworkError('无法连接后端，请确认 Spring Boot 已启动。')
  }
  if (!response.ok) {
    let detail: string | undefined
    if (path.startsWith('/alerts/') && response.status === 429)
      detail = '今日云端额度已用完或已暂停，可切换到本地 Mock。'
    if (path.startsWith('/demo/sources/') && response.status === 409)
      detail = '原导入键与请求内容冲突，请检查输入后发起新导入。'
    if (path.startsWith('/knowledge/')) {
      detail = response.status === 413 ? '文档超出上传或分块限制。' : undefined
      if (response.status < 500 && response.headers.get('Content-Type')?.includes('application/problem+json')) {
        const problem = await response.json().catch(() => null)
        if (typeof problem?.detail === 'string') detail = problem.detail
      }
    }
    throw new HttpError(response.status, detail)
  }
  return (response.status === 204 ? undefined : await response.json()) as T
}

export function postWithCsrf<T>(path: string, init?: RequestInit): Promise<T> {
  return writeWithCsrf<T>(path, 'POST', init)
}

export async function writeWithCsrf<T>(path: string, method: 'POST' | 'DELETE' | 'PATCH', init?: RequestInit): Promise<T> {
  const { headerName, token } = await requestApi<{ headerName: string; token: string }>('/auth/csrf', {
    signal: init?.signal,
  })
  const headers = new Headers(init?.headers)
  headers.set(headerName, token)
  return requestApi<T>(path, { ...init, headers, method })
}
