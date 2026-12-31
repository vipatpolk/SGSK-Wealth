import type {
  PortfolioAllocationResponse,
  PortfolioDividendResponse,
  PortfolioHoldingsResponse,
  PortfolioPerformanceResponse,
  PriceData,
  SymbolTransactionSummary,
} from '@sgsk-wealth/contracts';
import {
  buildLocalAllocationResponse,
  buildLocalDividendResponse,
  buildLocalHoldingsResponse,
  buildLocalPerformanceResponse,
  convertAllocationResponseCurrency,
  convertDividendResponseCurrency,
  convertHoldingsResponseCurrency,
  convertPerformanceResponseCurrency,
  processLocalTransactionsFifo,
} from '@sgsk-wealth/domain';

let inFlightRefresh: Promise<void> | null = null;

const SWR_CACHE_KEY = 'sgsk_cloud_portfolio_swr_v2';
const SWR_TTL_MS = 5 * 60 * 1000;

interface CloudSwrSnapshot {
  userId: string;
  cachedAt: number;
  exchangeRate: number;
  holdings: PortfolioHoldingsResponse;
  allocation: PortfolioAllocationResponse | null;
  performance: PortfolioPerformanceResponse | null;
  dividends: PortfolioDividendResponse | null;
}

function readSwrSnapshot(userId: string | null): CloudSwrSnapshot | null {
  if (!userId || typeof window === 'undefined') return null;
  try {
    const raw = window.sessionStorage.getItem(SWR_CACHE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as CloudSwrSnapshot;
    if (
      !parsed ||
      parsed.userId !== userId ||
      !parsed.holdings ||
      typeof parsed.cachedAt !== 'number' ||
      Date.now() - parsed.cachedAt > SWR_TTL_MS
    ) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

function writeSwrSnapshot(snapshot: CloudSwrSnapshot) {
  if (typeof window === 'undefined') return;
  try {
    window.sessionStorage.setItem(SWR_CACHE_KEY, JSON.stringify(snapshot));
  } catch {
    // Ignore sessionStorage quota errors
  }
}

function clearSwrSnapshot() {
  if (typeof window === 'undefined') return;
  try {
    window.sessionStorage.removeItem(SWR_CACHE_KEY);
  } catch {
    // Ignore storage errors
  }
}

export function usePortfolioData() {
  const { authState } = useAuth();
  const { settings } = useUserSettings();
  const { transactions } = useLocalPortfolio();
  const { request } = useApiClient();

  const exchangeRate = useState<number>('fx-usd-thb', () => 34.5);
  const hasRate = useState<boolean>('fx-has-rate', () => false);
  const loading = useState<boolean>('portfolio-loading', () => false);
  const errorMessage = useState<string | null>('portfolio-error', () => null);
  const isUnauthorizedError = useState<boolean>('portfolio-unauth-error', () => false);
  const pricesError = useState<boolean>('portfolio-prices-error', () => false);
  const dividendsLoading = useState<boolean>('portfolio-dividends-loading', () => false);
  const dividendsError = useState<string | null>('portfolio-dividends-error', () => null);
  const pricesMap = useState<Map<string, PriceData>>('prices-map', () => new Map());

  const cloudHoldings = useState<PortfolioHoldingsResponse | null>('cloud-holdings', () => null);
  const cloudDividends = useState<PortfolioDividendResponse | null>('cloud-dividends', () => null);
  const cloudAllocation = useState<PortfolioAllocationResponse | null>('cloud-allocation', () => null);
  const cloudPerformance = useState<PortfolioPerformanceResponse | null>('cloud-performance', () => null);

  const isCloudDataPending = computed(
    () =>
      authState.value.portfolioSource === 'google_sheets' &&
      Boolean(authState.value.accessToken) &&
      cloudHoldings.value === null &&
      !errorMessage.value,
  );
  const isDividendsPending = computed(
    () =>
      authState.value.portfolioSource === 'google_sheets' &&
      dividendsLoading.value &&
      cloudDividends.value === null &&
      !dividendsError.value,
  );

  watch(
    [() => authState.value.portfolioSource, () => authState.value.accessToken],
    ([source, token]) => {
      cloudHoldings.value = null;
      cloudDividends.value = null;
      cloudAllocation.value = null;
      cloudPerformance.value = null;
      dividendsError.value = null;
      dividendsLoading.value = false;
      if (source === 'google_sheets' && token) {
        const snap = readSwrSnapshot(authState.value.userId);
        if (snap) {
          cloudHoldings.value = snap.holdings;
          cloudAllocation.value = snap.allocation;
          cloudPerformance.value = snap.performance;
          cloudDividends.value = snap.dividends;
          if (snap.exchangeRate > 0) {
            exchangeRate.value = snap.exchangeRate;
            hasRate.value = true;
          }
        }
        void refreshAll();
      } else {
        clearSwrSnapshot();
      }
    },
  );

  async function refreshExchangeRate() {
    try {
      const res = await request<{ rate: string | number }>('/price/exchange-rate', {
        query: { from_currency: 'USD', to_currency: 'THB' },
      });
      const parsed = Number(res.rate);
      if (Number.isFinite(parsed) && parsed > 0) {
        exchangeRate.value = parsed;
        hasRate.value = true;
      }
    } catch {
      // Keep cached/default rate when offline
    }
  }

  const localFifo = computed(() => processLocalTransactionsFifo(transactions.value));

  const holdings = computed<PortfolioHoldingsResponse>(() => {
    if (authState.value.portfolioSource === 'google_sheets' && cloudHoldings.value) {
      return convertHoldingsResponseCurrency(
        cloudHoldings.value,
        settings.value.currency,
        exchangeRate.value,
      );
    }
    return buildLocalHoldingsResponse(
      transactions.value,
      'all',
      settings.value.currency,
      pricesMap.value,
      exchangeRate.value,
      settings.value.language,
      localFifo.value,
    );
  });

  const transactionSummaries = computed<SymbolTransactionSummary[]>(() => {
    if (
      authState.value.portfolioSource === 'google_sheets' &&
      cloudHoldings.value?.transactionSummaries
    ) {
      return cloudHoldings.value.transactionSummaries;
    }
    return localFifo.value.transactionSummaries;
  });

  const dividends = computed<PortfolioDividendResponse>(() => {
    if (authState.value.portfolioSource === 'google_sheets' && cloudDividends.value) {
      return convertDividendResponseCurrency(
        cloudDividends.value,
        settings.value.currency,
        exchangeRate.value,
      );
    }
    return buildLocalDividendResponse(
      transactions.value,
      settings.value.currency,
      pricesMap.value,
      exchangeRate.value,
      settings.value.language,
      holdings.value,
    );
  });

  async function refreshLocalPrices() {
    const { openSummaries, closedSummaries } = localFifo.value;
    if (openSummaries.length === 0 && closedSummaries.length === 0) {
      await refreshExchangeRate();
      return;
    }

    const seen = new Set<string>();
    const summaries: { symbol: string; assetType?: string; metadataOnly?: string }[] = [];
    for (const s of openSummaries) {
      if (!seen.has(s.symbol)) {
        seen.add(s.symbol);
        summaries.push({ symbol: s.symbol, assetType: s.assetType });
      }
    }
    for (const s of closedSummaries) {
      if (!seen.has(s.symbol)) {
        seen.add(s.symbol);
        summaries.push({ symbol: s.symbol, assetType: s.assetType, metadataOnly: 'true' });
      }
    }

    const merged = new Map<string, PriceData>();
    let hadPriceFailure = false;
    for (let i = 0; i < summaries.length; i += 50) {
      const chunk = summaries.slice(i, i + 50);
      try {
        const resp = await request<{ prices?: Record<string, PriceData>; rate?: number }>(
          '/price/fetch-prices',
          {
            method: 'POST',
            body: { summaries: chunk },
          },
        );
        if (resp?.rate && Number(resp.rate) > 0) {
          exchangeRate.value = Number(resp.rate);
          hasRate.value = true;
        }
        if (resp?.prices) {
          for (const [k, v] of Object.entries(resp.prices)) {
            merged.set(k, v);
          }
        }
      } catch {
        hadPriceFailure = true;
      }
    }
    pricesError.value = hadPriceFailure;
    if (merged.size > 0) {
      pricesMap.value = merged;
    }
  }

  watch(
    () => transactions.value,
    () => {
      if (authState.value.portfolioSource === 'local') {
        void refreshLocalPrices();
      }
    },
  );

  const allocation = computed<PortfolioAllocationResponse>(() => {
    if (authState.value.portfolioSource === 'google_sheets' && cloudAllocation.value) {
      return convertAllocationResponseCurrency(
        cloudAllocation.value,
        settings.value.currency,
        exchangeRate.value,
      );
    }
    return buildLocalAllocationResponse(
      transactions.value,
      settings.value.targetAllocations,
      settings.value.currency,
      pricesMap.value,
      exchangeRate.value,
      settings.value.language,
      holdings.value,
    );
  });

  function getPerformance(timeframe = 'ALL', startDate = '', endDate = ''): PortfolioPerformanceResponse {
    if (authState.value.portfolioSource === 'google_sheets' && cloudPerformance.value) {
      return convertPerformanceResponseCurrency(
        cloudPerformance.value,
        settings.value.currency,
        exchangeRate.value,
      );
    }
    return buildLocalPerformanceResponse(
      transactions.value,
      timeframe,
      startDate,
      endDate,
      settings.value.currency,
      pricesMap.value,
      exchangeRate.value,
      settings.value.language,
      timeframe === 'ALL' && !startDate && !endDate ? holdings.value : undefined,
    );
  }

  async function refreshDividends() {
    if (authState.value.portfolioSource !== 'google_sheets' || !authState.value.accessToken) return;
    dividendsLoading.value = true;
    dividendsError.value = null;
    try {
      cloudDividends.value = await request<PortfolioDividendResponse>('/portfolio/dividend', {
        bearerToken: authState.value.accessToken,
        userId: authState.value.userId,
        query: { tab_id: 'all', currency: settings.value.currency },
        timeoutMs: 45000,
      });
      if (authState.value.userId && cloudHoldings.value) {
        writeSwrSnapshot({
          userId: authState.value.userId,
          cachedAt: Date.now(),
          exchangeRate: exchangeRate.value,
          holdings: cloudHoldings.value,
          allocation: cloudAllocation.value,
          performance: cloudPerformance.value,
          dividends: cloudDividends.value,
        });
      }
    } catch (err) {
      dividendsError.value = err instanceof Error ? err.message : 'Unable to load dividend data';
    } finally {
      dividendsLoading.value = false;
    }
  }

  async function refreshAll() {
    if (inFlightRefresh) {
      return inFlightRefresh;
    }

    const run = async () => {
      loading.value = true;
      errorMessage.value = null;
      isUnauthorizedError.value = false;
      dividendsError.value = null;
      try {
        if (authState.value.backendError) {
          await useAuth().refreshSession();
        }
        if (authState.value.backendError) {
          errorMessage.value = authState.value.backendError;
          return;
        }
        if (authState.value.portfolioSource === 'google_sheets' && authState.value.accessToken) {
          const authOpts = {
            bearerToken: authState.value.accessToken,
            userId: authState.value.userId,
          };
          const curr = settings.value.currency;
          const allocBody = settings.value.targetAllocations
            ? { targetAllocation: settings.value.targetAllocations }
            : {};

          let bootstrapped = false;
          try {
            const boot = await request<{
              holdings: PortfolioHoldingsResponse;
              allocation: PortfolioAllocationResponse;
              performance: PortfolioPerformanceResponse;
            }>('/portfolio/bootstrap', {
              ...authOpts,
              method: 'POST',
              body: allocBody,
              query: { tab_id: 'all', currency: curr },
              timeoutMs: 30000,
            });
            if (boot?.holdings) {
              cloudHoldings.value = boot.holdings;
              if (boot.holdings.exchangeRate > 0) {
                exchangeRate.value = boot.holdings.exchangeRate;
                hasRate.value = true;
              }
              if (boot.allocation) cloudAllocation.value = boot.allocation;
              if (boot.performance) cloudPerformance.value = boot.performance;
              bootstrapped = true;
            }
          } catch {
            // Fallback to individual endpoints when bootstrap is unavailable (e.g. older backend or E2E route mocks)
          }

          if (!bootstrapped) {
            // Warm valuation_base cache once before fanning out allocation, performance, and dividends.
            const h = await request<PortfolioHoldingsResponse>('/portfolio/holdings', {
              ...authOpts,
              query: { tab_id: 'all', currency: curr },
              timeoutMs: 30000,
            });
            cloudHoldings.value = h;
            if (h.exchangeRate > 0) {
              exchangeRate.value = h.exchangeRate;
              hasRate.value = true;
            }

            const [allocRes, perfRes] = await Promise.allSettled([
              request<PortfolioAllocationResponse>('/portfolio/allocation', {
                ...authOpts,
                method: 'POST',
                body: allocBody,
                query: { currency: curr },
                timeoutMs: 25000,
              }),
              request<PortfolioPerformanceResponse>('/portfolio/performance', {
                ...authOpts,
                query: { timeframe: 'ALL', currency: curr },
                timeoutMs: 25000,
              }),
            ]);

            if (allocRes.status === 'fulfilled') {
              cloudAllocation.value = allocRes.value;
            }
            if (perfRes.status === 'fulfilled') {
              cloudPerformance.value = perfRes.value;
            }
          }

          const dividendsPromise = refreshDividends();
          if (authState.value.userId && cloudHoldings.value) {
            writeSwrSnapshot({
              userId: authState.value.userId,
              cachedAt: Date.now(),
              exchangeRate: exchangeRate.value,
              holdings: cloudHoldings.value,
              allocation: cloudAllocation.value,
              performance: cloudPerformance.value,
              dividends: cloudDividends.value,
            });
          }
          void dividendsPromise;
        } else {
          await refreshLocalPrices();
        }
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Unable to load portfolio data';
        errorMessage.value = msg;
        isUnauthorizedError.value = /401|unauthorized|expired/i.test(msg);
      } finally {
        loading.value = false;
      }
    };

    inFlightRefresh = run().finally(() => {
      inFlightRefresh = null;
    });
    return inFlightRefresh;
  }

  async function refreshPerformance(timeframe: string, startDate = '', endDate = '') {
    if (authState.value.portfolioSource !== 'google_sheets' || !authState.value.accessToken) return;
    try {
      cloudPerformance.value = await request<PortfolioPerformanceResponse>('/portfolio/performance', {
        bearerToken: authState.value.accessToken,
        userId: authState.value.userId,
        query: {
          timeframe,
          currency: settings.value.currency,
          ...(startDate ? { start_date: startDate } : {}),
          ...(endDate ? { end_date: endDate } : {}),
        },
      });
    } catch {
      // Keep existing performance snapshot on transient error
    }
  }

  return {
    exchangeRate,
    hasRate,
    pricesMap,
    pricesError,
    loading,
    isCloudDataPending,
    isDividendsPending,
    errorMessage,
    isUnauthorizedError,
    dividendsLoading,
    dividendsError,
    holdings,
    transactionSummaries,
    dividends,
    allocation,
    getPerformance,
    refreshPerformance,
    refreshDividends,
    refreshAll,
  };
}
