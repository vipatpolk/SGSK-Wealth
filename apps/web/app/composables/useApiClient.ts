export function useApiClient() {
  const config = useRuntimeConfig();
  const nativePlatform = useNativePlatform();
  const baseUrl = nativePlatform.resolveApiBaseUrl(String(config.public.apiBaseUrl || '/api/v1'));

  async function request<T>(
    path: string,
    options: {
      method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
      query?: Record<string, string | number | undefined>;
      body?: unknown;
      bearerToken?: string | null;
      userId?: string | null;
      timeoutMs?: number;
      retry?: number;
    } = {},
  ): Promise<T> {
    const method = options.method ?? 'GET';
    const headers: Record<string, string> = {
      'X-App-Source': nativePlatform.isNative() ? 'SGSK-Wealth-Capacitor' : 'SGSK-Wealth-Client',
    };
    if (options.bearerToken) {
      headers.Authorization = `Bearer ${options.bearerToken}`;
    }
    if (options.userId) {
      headers['x-user-id'] = options.userId;
    }

    return await $fetch<T>(`${baseUrl}${path}`, {
      method,
      query: options.query,
      body: options.body as Record<string, unknown> | undefined,
      headers,
      timeout: options.timeoutMs ?? 25000,
      ...(method === 'GET'
        ? {
            retry: options.retry ?? 1,
            retryDelay: 600,
            retryStatusCodes: [408, 429, 502, 503, 504],
          }
        : {}),
    });
  }

  return { request, baseUrl };
}
