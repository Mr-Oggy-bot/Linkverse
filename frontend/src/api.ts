import type { Traffic } from './types';
import { parseSse } from './lib.mjs';

export const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');
const SESSION_KEY = 'linkverse-session';
let token = sessionStorage.getItem(SESSION_KEY) || '';
export function getToken() { return token; }
export function setToken(value: string) {
  token = value;
  if (value) sessionStorage.setItem(SESSION_KEY, value); else sessionStorage.removeItem(SESSION_KEY);
}

export class ApiError extends Error {
  constructor(message: string, public status: number, public code: string) { super(message); }
}

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (options.body) headers.set('Content-Type', 'application/json');
  let response: Response;
  try { response = await fetch(`${API_BASE}/api${path}`, { ...options, headers }); }
  catch { throw new ApiError('We couldn’t reach the workspace. Check that the backend is running.', 0, 'OFFLINE'); }
  const result = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (result.error?.code === 'UNAUTHENTICATED') window.dispatchEvent(new Event('linkverse:session-expired'));
    throw new ApiError(result.error?.details?.length ? result.error.details.join(' · ') : result.error?.message || 'Something didn’t go through. Please try again.', response.status, result.error?.code || 'REQUEST_FAILED');
  }
  return result.data as T;
}

export async function streamTraffic(signal: AbortSignal, onState: (state: string) => void, onClick: (traffic: Traffic) => void) {
  while (!signal.aborted) {
    try {
      onState('Connecting');
      const response = await fetch(`${API_BASE}/api/analytics/live`, { headers: { Authorization: `Bearer ${token}` }, signal });
      if (response.status === 401) { window.dispatchEvent(new Event('linkverse:session-expired')); return; }
      if (!response.ok || !response.body) throw new Error('Stream unavailable');
      const reader = response.body.getReader(); const decoder = new TextDecoder(); let buffer = '';
      onState('Connected');
      try {
        while (!signal.aborted) {
          const chunk = await reader.read();
          if (chunk.done) break;
          buffer += decoder.decode(chunk.value, { stream: true });
          const parsed = parseSse(buffer); buffer = parsed.remainder;
          for (const item of parsed.events) if (item?.event === 'click') onClick(item.data as Traffic);
        }
      } finally { reader.releaseLock(); }
    } catch { if (signal.aborted) return; }
    if (!signal.aborted) {
      onState('Reconnecting');
      await new Promise<void>(resolve => {
        const timer = setTimeout(done, 3000);
        function done() { clearTimeout(timer); signal.removeEventListener('abort', done); resolve(); }
        signal.addEventListener('abort', done, { once: true });
      });
    }
  }
}
