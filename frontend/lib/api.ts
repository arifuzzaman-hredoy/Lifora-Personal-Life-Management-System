export class ApiError extends Error {
  status: number;
  fieldErrors: Record<string, string>;
  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

type Options = {
  method?: string;
  body?: unknown;
  signal?: AbortSignal;
  skipAuthRedirect?: boolean;
};

export function getDesktopToken(): string | null {
  if (typeof window === 'undefined') return null;
  try {
    return window.localStorage.getItem('lifora_desktop_token');
  } catch {
    return null;
  }
}

export function setDesktopToken(token: string | null) {
  if (typeof window === 'undefined') return;
  try {
    if (token) window.localStorage.setItem('lifora_desktop_token', token);
    else window.localStorage.removeItem('lifora_desktop_token');
  } catch {
    /* ignore storage errors */
  }
}

export function isDesktopClient(): boolean {
  if (typeof window === 'undefined') return false;
  return Boolean(getDesktopToken()) || /tauri/i.test(window.navigator.userAgent);
}

export async function api<T = unknown>(path: string, options: Options = {}): Promise<T> {
  const method = (options.method || 'GET').toUpperCase();
  const headers: Record<string, string> = {
    'X-Requested-With': 'lifora-web',
    Accept: 'application/json',
  };
  const token = getDesktopToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  let body: BodyInit | undefined;
  if (options.body !== undefined) {
    if (options.body instanceof FormData) {
      body = options.body;
    } else {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(options.body);
    }
  }
  if (isDesktopClient()) headers['X-Lifora-Client'] = 'desktop';

  let res: Response;
  try {
    res = await fetch(path, { method, headers, body, credentials: 'include', signal: options.signal, cache: 'no-store' });
  } catch (e) {
    if ((e as Error).name === 'AbortError') throw e;
    throw new ApiError(0, 'Cannot reach the LIFORA API. Check your connection and try again.');
  }

  if (res.status === 204) return undefined as T;
  const text = await res.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }
  if (!res.ok) {
    const obj = (data && typeof data === 'object' ? data : {}) as Record<string, unknown>;
    const fieldErrors = (obj.fieldErrors as Record<string, string>) || {};
    let message = typeof obj.message === 'string' ? obj.message : typeof obj.error === 'string' ? obj.error : '';
    if (!message && typeof data === 'string' && data.length < 300) message = data;
    if (!message) message = `Request failed (${res.status})`;
    if (!options.skipAuthRedirect && res.status === 401 && !path.startsWith('/api/v1/auth/')) {
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('lifora:unauthorized'));
    }
    throw new ApiError(res.status, message, fieldErrors);
  }
  return data as T;
}

export const get = <T = unknown>(path: string) => api<T>(path);
export const post = <T = unknown>(path: string, body?: unknown) => api<T>(path, { method: 'POST', body: body === undefined ? {} : body });
export const put = <T = unknown>(path: string, body: unknown) => api<T>(path, { method: 'PUT', body });
export const patch = <T = unknown>(path: string, body: unknown) => api<T>(path, { method: 'PATCH', body });
export const del = <T = unknown>(path: string) => api<T>(path, { method: 'DELETE' });

export function qs(params: Record<string, string | number | boolean | null | undefined>): string {
  const sp = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v === undefined || v === null || v === '') continue;
    sp.set(k, String(v));
  }
  const s = sp.toString();
  return s ? `?${s}` : '';
}

export function errorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    const fields = Object.entries(e.fieldErrors);
    if (fields.length) return `${e.message} (${fields.map(([k, v]) => `${k}: ${v}`).join(', ')})`;
    return e.message;
  }
  if (e instanceof Error) return e.message;
  return 'Something went wrong';
}
