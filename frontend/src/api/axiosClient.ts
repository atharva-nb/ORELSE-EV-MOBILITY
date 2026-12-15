import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

export class ApiError extends Error {
  status?: number;
  code?: string;

  constructor(message: string, status?: number, code?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

export function isForbiddenError(err: unknown): boolean {
  return err instanceof ApiError && err.status === 403;
}

// Backend base URL from environment or fallback
const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

export const axiosClient = axios.create({
  baseURL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

// Request interceptor: Attach JWT bearer token if present
axiosClient.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = localStorage.getItem('orelse_token');
    if (token && config.headers) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error: AxiosError) => Promise.reject(error)
);

// Single in-flight refresh shared by concurrent 401 responses.
let refreshInFlight: Promise<string | null> | null = null;

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = localStorage.getItem('orelse_refresh_token');
  if (!refreshToken) return null;
  try {
    // Plain axios: must not go through this client's interceptors (avoids refresh loops).
    const res = await axios.post(`${baseURL}/auth/refresh`, { refreshToken }, { timeout: 15000 });
    const data = res.data?.data ?? res.data;
    if (!data?.accessToken) return null;
    localStorage.setItem('orelse_token', data.accessToken);
    if (data.refreshToken) localStorage.setItem('orelse_refresh_token', data.refreshToken);
    return data.accessToken as string;
  } catch {
    return null;
  }
}

function endSession() {
  localStorage.removeItem('orelse_token');
  localStorage.removeItem('orelse_refresh_token');
  if (typeof window !== 'undefined' && !window.location.pathname.includes('/login') && !window.location.pathname.startsWith('/activate')) {
    window.location.href = '/login?expired=true';
  }
}

// Response interceptor: Extract payload and preserve HTTP error semantics
axiosClient.interceptors.response.use(
  (response) => {
    if (response.data && typeof response.data === 'object' && 'data' in response.data) {
      return response.data.data;
    }
    return response.data;
  },
  async (error: AxiosError<{ error?: string | { message?: string; code?: string }; message?: string; validationErrors?: Record<string, string> }>) => {
    const status = error.response?.status;

    if (status === 401) {
      const original = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined;
      const requestUrl = original?.url || '';
      const isAuthCall = requestUrl.includes('/auth/login') || requestUrl.includes('/auth/refresh');
      if (!isAuthCall) {
        // Access token expired or was rejected: try the refresh token once, then retry.
        if (original && !original._retried) {
          original._retried = true;
          refreshInFlight = refreshInFlight ?? refreshAccessToken().finally(() => { refreshInFlight = null; });
          const newToken = await refreshInFlight;
          if (newToken) {
            original.headers.Authorization = `Bearer ${newToken}`;
            return axiosClient(original);
          }
        }
        endSession();
      }
    }

    const nestedError = error.response?.data?.error;
    const nestedMsg = typeof nestedError === 'object' ? nestedError?.message : nestedError;
    const code = typeof nestedError === 'object' ? nestedError?.code : undefined;

    const baseMessage =
      error.response?.data?.message ||
      nestedMsg ||
      error.message ||
      'An unexpected network error occurred. Please check connectivity.';
    // Field-level validation errors from the backend (ErrorResponse.validationErrors) are appended
    // so forms can show which field is wrong instead of only "validation failed".
    const fieldErrors = error.response?.data?.validationErrors;
    const message =
      fieldErrors && Object.keys(fieldErrors).length > 0
        ? `${baseMessage} ${Object.entries(fieldErrors).map(([f, m]) => `${f}: ${m}`).join('; ')}`
        : baseMessage;

    return Promise.reject(new ApiError(message, status, code));
  }
);

export default axiosClient;
