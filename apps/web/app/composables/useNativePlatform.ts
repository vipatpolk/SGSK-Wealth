export type NativePlatform = 'ios' | 'android' | 'web';

export interface PlatformListenerHandle {
  remove: () => Promise<void>;
}

export function resolveNativeApiBaseUrl(
  _platform: NativePlatform = 'web',
  configuredBaseUrl: string = '/api/v1',
): string {
  const trimmed = configuredBaseUrl.trim().replace(/\/$/, '');
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed;
  }
  const suffix = trimmed.startsWith('/') ? trimmed : `/${trimmed}`;
  return suffix || '/api/v1';
}

export function statusBarBackgroundColor(theme: 'dark' | 'light'): string {
  return theme === 'dark' ? '#0B1220' : '#FFFFFF';
}

export function useNativePlatform() {
  function getPlatform(): NativePlatform {
    return 'web';
  }

  function isNative(): boolean {
    return false;
  }

  function resolveApiBaseUrl(configuredBaseUrl: string = '/api/v1'): string {
    return resolveNativeApiBaseUrl('web', configuredBaseUrl);
  }

  async function hideSplashScreen(): Promise<void> {
    // No-op on web; native iOS (SwiftUI) and Android (Jetpack Compose) manage their own splash screens.
  }

  async function syncStatusBar(_theme: 'dark' | 'light'): Promise<void> {
    // No-op on web.
  }

  async function triggerHapticSelection(): Promise<void> {
    // No-op on web.
  }

  async function triggerHapticImpact(_style: 'light' | 'medium' | 'heavy' = 'light'): Promise<void> {
    // No-op on web.
  }

  async function registerBackButtonHandler(
    _onBack: () => boolean | Promise<boolean>,
  ): Promise<PlatformListenerHandle | null> {
    return null;
  }

  async function getPreference(key: string): Promise<string | null> {
    try {
      if (typeof localStorage !== 'undefined') {
        return localStorage.getItem(key);
      }
    } catch {
      // Ignore storage errors
    }
    return null;
  }

  async function setPreference(key: string, value: string): Promise<void> {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(key, value);
      }
    } catch {
      // Ignore storage errors
    }
  }

  async function removePreference(key: string): Promise<void> {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.removeItem(key);
      }
    } catch {
      // Ignore storage errors
    }
  }

  return {
    getPlatform,
    isNative,
    resolveApiBaseUrl,
    hideSplashScreen,
    syncStatusBar,
    triggerHapticSelection,
    triggerHapticImpact,
    registerBackButtonHandler,
    getPreference,
    setPreference,
    removePreference,
  };
}
