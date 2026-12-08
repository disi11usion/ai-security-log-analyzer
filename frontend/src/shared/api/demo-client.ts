const apiRoot = '/api/v1/demo'

export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(apiRoot + path, init)
  } catch (error) {
    if (init?.signal?.aborted) throw error
    throw new Error('无法连接后端，请确认 Spring Boot 已启动。')
  }

  if (!response.ok) {
    if (response.status >= 500) throw new Error('后端暂不可用，请检查 Spring Boot 和数据库。')
    if (response.status === 404) throw new Error('未找到该资源，请刷新列表。')
    if (response.status === 413) throw new Error('日志文本最多 100 行、64 KiB。')
    throw new Error(`请求失败（HTTP ${response.status}），请重试。`)
  }
  return response.json() as Promise<T>
}
