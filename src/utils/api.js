import { fetchEventSource } from '@microsoft/fetch-event-source';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8081/api';

const AUTH_STORAGE_KEY = 'xin晴-auth';
let unauthorizedHandler = null;
let lastUnauthorizedAt = 0;

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler;
}

function handleUnauthorized() {
  clearAuth();
  const now = Date.now();
  if (unauthorizedHandler && now - lastUnauthorizedAt > 1200) {
    lastUnauthorizedAt = now;
    unauthorizedHandler();
  }
}

export class ApiError extends Error {
  constructor(message, status = 0) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

export function getAuth() {
  try {
    return JSON.parse(localStorage.getItem(AUTH_STORAGE_KEY) || 'null');
  } catch {
    return null;
  }
}

export function saveAuth(auth) {
  localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(auth));
}

export function clearAuth() {
  localStorage.removeItem(AUTH_STORAGE_KEY);
}

export function authHeaders() {
  const token = getAuth()?.token;
  return token ? { token } : {};
}

async function unwrap(response) {
  if (response.status === 401) {
    handleUnauthorized();
    throw new ApiError('登录状态已过期，请重新登录', 401);
  }
  const payload = await response.json().catch(() => null);
  if (!response.ok || !payload || payload.code !== 0) {
    throw new ApiError(payload?.message || `请求失败（${response.status}）`, response.status);
  }
  return payload.data;
}

export async function request(path, options = {}) {
  const { auth = true, ...rest } = options;
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...rest,
    headers: {
      'Content-Type': 'application/json',
      ...(auth ? authHeaders() : {}),
      ...(rest.headers || {}),
    },
  });
  return unwrap(response);
}

/**
 * 以 SSE 方式请求对话接口，服务端会依次推送 start / delta / done 事件，
 * 出错时推送 error 事件。handlers 按事件类型分发。
 */
async function openChatStream(path, body, handlers = {}, signal = undefined) {
  const notify = (type, payload) => handlers[type]?.(payload);

  await fetchEventSource(`${API_BASE_URL}${path}`, {
    method: 'POST',
    signal,
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...authHeaders(),
    },
    body: JSON.stringify(body),
    async onopen(response) {
      if (response.status === 401) {
        handleUnauthorized();
        throw new ApiError('登录状态已过期，请重新登录', 401);
      }
      if (!response.ok) {
        const payload = await response.json().catch(() => null);
        const fallback =
          response.status === 429
            ? '请求过于频繁，请稍后再试'
            : `咨询服务暂时不可用（${response.status}）`;
        throw new ApiError(payload?.message || fallback, response.status);
      }
      const contentType = response.headers.get('content-type') || '';
      if (!contentType.includes('text/event-stream')) {
        throw new ApiError('咨询服务返回了非预期响应');
      }
    },
    onmessage(event) {
      if (!event.data || event.data === '[DONE]') return;
      let payload;
      try {
        payload = JSON.parse(event.data);
      } catch {
        payload = { type: 'delta', content: event.data };
      }
      if (payload.type === 'error') {
        throw new ApiError(payload.message || '咨询服务暂时不可用');
      }
      notify(payload.type, payload);
    },
    onclose() {},
    onerror(error) {
      throw error instanceof Error ? error : new ApiError('咨询服务连接中断');
    },
  });
}

/** 发送一条新消息并流式接收回复（支持陪伴模式 mode 与 AbortSignal 中止）。 */
export function streamChat({ sessionId, userMessage, mode = 'gentle', signal }, handlers = {}) {
  return openChatStream('/chat/stream', { sessionId, userMessage, mode }, handlers, signal);
}

/** 让 AI 重新生成当前会话的最后一条回复。 */
export function regenerateChat({ sessionId, mode = 'gentle', signal }, handlers = {}) {
  return openChatStream('/chat/regenerate', { sessionId, mode }, handlers, signal);
}

/** 为指定会话生成「心灵洞察胶囊」。 */
export function generateConversationInsight(sessionId) {
  return request(`/chat/conversations/${sessionId}/insight`, { method: 'POST' });
}

/** 情绪手账 API */
export function fetchMoodOverview(days = 14) {
  return request(`/mood/overview?days=${days}`);
}

export function createMoodLog(payload) {
  return request('/mood', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function deleteMoodLog(id) {
  return request(`/mood/${id}`, { method: 'DELETE' });
}

/** 退出登录：先让后端吊销 token，再清掉本地登录态。 */
export async function logout() {
  if (getAuth()?.token) {
    try {
      await request('/user/logout', { method: 'POST' });
    } catch {
      // 网络异常或 token 已失效时也要能正常退出
    }
  }
  clearAuth();
}

/** 下载后端生成的 CSV（自动带上登录 token）。 */
export async function downloadCsv(path, filename) {
  const response = await fetch(`${API_BASE_URL}${path}`, { headers: authHeaders() });
  if (response.status === 401) {
    handleUnauthorized();
    throw new ApiError('登录状态已过期，请重新登录', 401);
  }
  if (!response.ok) {
    throw new ApiError(`导出失败（${response.status}）`, response.status);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

/** 知识分类名称列表（公开接口），前端不再写死分类。 */
export async function fetchCategories() {
  const tree = await request('/knowledge/category/tree', { auth: false });
  return (tree || []).flatMap((node) => [
    node.name,
    ...(node.children || []).map((child) => child.name),
  ]);
}
