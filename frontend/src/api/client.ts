import { matchesRuntime } from '../deployment';
const API_ORIGIN = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');
const BASE = `${API_ORIGIN}/api/v1`;
let accessToken: string | null = null;
let expiresAt = 0;
let lastActivity = Date.now();
const idleMs = 10 * 60 * 1000;

// Retire Phase 1 session data on upgrade.
try {
  for (const key of Object.keys(sessionStorage)) {
    if (/^aegiscare\..*(access_token|expires_at)$/.test(key)) sessionStorage.removeItem(key);
  }
} catch { /* Storage is optional. */ }

// Probe without credentials before allowing a sign-in or restoring a session.
export async function checkEnvironment(signal: AbortSignal): Promise<void> {
  const mode = import.meta.env.MODE;
  if (!matchesRuntime(mode, API_ORIGIN, mode)) throw new Error('Invalid API origin');
  const response = await fetch(`${BASE}/system/health`, {
    cache: 'no-store', credentials: 'omit', redirect: 'error',
    signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
  });
  if (!response.ok || !matchesRuntime(mode, API_ORIGIN, (await response.json()).environment)) {
    throw new Error('Environment mismatch');
  }
}

export interface AuthUser {
  id: string;
  email: string;
  fullName: string;
  role: 'ADMIN' | 'CLINIC_ADMIN' | 'RECEPTIONIST' | 'CLINICIAN' | 'COORDINATOR';
  hospitalId: string | null;
}

export interface AuthResponse {
  accessToken: string;
  expiresIn: number;
  user: AuthUser;
}

let expiryTimer: number | undefined;

export class ApiError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export function clearSession(): void {
  window.clearTimeout(expiryTimer);
  accessToken = null;
  expiresAt = 0;
}

function expire(): void {
  clearSession();
  window.dispatchEvent(new Event('aegiscare:auth-expired'));
}

export function getAccessToken(): string | null {
  if (Date.now() >= expiresAt || Date.now() - lastActivity >= idleMs) clearSession();
  return accessToken;
}

function armExpiry(): void {
  window.clearTimeout(expiryTimer);
  if (accessToken) expiryTimer = window.setTimeout(expire, Math.max(0, Math.min(expiresAt, lastActivity + idleMs) - Date.now()));
}

export function beginSession(result: AuthResponse): void {
  accessToken = result.accessToken;
  lastActivity = Date.now();
  expiresAt = lastActivity + result.expiresIn * 1000;
  armExpiry();
}

for (const event of ['pointerdown', 'keydown']) {
  window.addEventListener(event, () => {
    if (!accessToken) return;
    if (!getAccessToken()) { expire(); return; }
    lastActivity = Date.now();
    armExpiry();
  }, { capture: true });
}

function logout(): void {
  const token = accessToken;
  clearSession();
  if (token) {
    void fetch(`${BASE}/auth/logout`, { method: 'POST', credentials: 'omit', redirect: 'error',
      keepalive: true, headers: { Authorization: `Bearer ${token}` } })
      .then(response => { if (!response.ok && response.status !== 401) throw new Error(); })
      .catch(() => window.alert('Signed out of this tab. Server sign-out could not be confirmed. Ask an administrator to revoke other sessions.'));
  }
}

async function request<T>(path: string, options: RequestInit = {}, audio = false): Promise<T> {
  const headers = new Headers(options.headers);
  if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json');
  const login = path.startsWith('/auth/') && path !== '/auth/me';
  const token = login ? null : getAccessToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  const timeout = AbortSignal.timeout(path.startsWith('/voice/') ? 30_000 : 20_000);
  const signal = options.signal ? AbortSignal.any([options.signal, timeout]) : timeout;
  let res: Response;
  try {
    res = await fetch(`${BASE}${path}`, { ...options, signal, headers, credentials: 'omit', cache: 'no-store', redirect: 'error' });
  } catch {
    throw new ApiError(0, timeout.aborted ? 'Request timed out. Refresh to check the latest data.'
      : 'Cannot reach the service. Check your connection and retry.');
  }
  if (!res.ok) {
    if (res.status === 401 && !login && token === accessToken) expire();
    const body = await res.json().catch(() => null);
    const message = typeof body?.message === 'string' ? body.message : body?.error;
    const fallback = res.status === 403 ? 'Your role cannot perform this action.'
      : res.status === 503 ? 'This service is unavailable.' : 'Request failed. Please try again.';
    throw new ApiError(res.status, typeof message === 'string' ? message.slice(0, 300) : fallback);
  }
  if (res.status === 204 || res.status === 202) return undefined as T;
  return (audio ? res.blob() : res.json()) as Promise<T>;
}

async function login(email: string, password: string, signal?: AbortSignal, otp = ''): Promise<void> {
  const result = await request<AuthResponse>('/auth/login', {
    method: 'POST', body: JSON.stringify({ email, password, otp }), signal,
  });
  if (signal?.aborted) return;
  beginSession(result);
}

export const api = {
  get: <T>(path: string, signal?: AbortSignal) => request<T>(path, { signal }),
  post: <T>(path: string, body: unknown) =>
    request<T>(path, { method: 'POST', body: JSON.stringify(body) }),
  patch: <T = void>(path: string, body?: unknown) =>
    request<T>(path, { method: 'PATCH', body: JSON.stringify(body) }),
  login,
  logout,
  transcribeAudio: (audio: Blob, signal?: AbortSignal) => {
    const form = new FormData();
    form.append('audio', audio, 'recording.webm');
    return request<{ transcript: string }>('/voice/transcribe', { method: 'POST', body: form, signal });
  },
  synthesizeSpeech: (text: string, signal?: AbortSignal) =>
    request<Blob>('/voice/speak', { method: 'POST', body: JSON.stringify({ text }), signal }, true),
};

export interface StorageStatus {
  mode: string;
  detail: string;
  connected: boolean;
}

export interface HealthResponse {
  environment: string;
  status: string;
  storage: StorageStatus;
}

export interface DashboardSummary {
  hospital_load_pct: number;
  hospitals_tracked: number;
  available_beds: number;
  priority_cases: Array<{ patient_id: string; risk_score: number; severity: string }>;
  active_emergencies: number;
  total_sessions: number;
  risk_distribution: Record<string, number>;
  recent_activity: Array<{
    patient_id: string;
    severity: string;
    risk_score: number;
    started_at: string;
  }>;
}

export interface AnalyzeResponse {
  analysis: {
    severity: string;
    risk_score: number;
    reasoning: string;
    follow_up_question: string;
    escalation_needed: boolean;
  };
  current_state: Record<string, unknown>;
}


export interface CoordinationSummary {
  active_emergencies: number;
  pending_appointments: number;
  doctors_available: number;
  doctors_total: number;
}

export interface QueueItem {
  patient_id: string;
  risk_score: number;
  action: string;
}

export interface Doctor {
  hospital_id: string;
  id: string;
  full_name: string;
  specialty: string;
  department: string;
  status: string;
}

export interface VolumePoint {
  bucket_start: string;
  hour: string;
  patients: number;
}
