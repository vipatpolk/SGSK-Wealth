import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';

const APP_DIR = path.resolve(__dirname, '../app');

describe('Frontend loading resilience & timeout safeguards', () => {
  it('configures explicit timeoutMs and GET retry defaults in useApiClient', () => {
    const src = fs.readFileSync(path.join(APP_DIR, 'composables/useApiClient.ts'), 'utf8');
    expect(src).toContain('timeoutMs?: number');
    expect(src).toContain('options.timeoutMs ?? 25000');
    expect(src).toContain('retryStatusCodes: [408, 429, 502, 503, 504]');
  });

  it('deduplicates refreshAll and isolates dividend failures in usePortfolioData', () => {
    const src = fs.readFileSync(path.join(APP_DIR, 'composables/usePortfolioData.ts'), 'utf8');
    expect(src).toContain('let inFlightRefresh: Promise<void> | null = null;');
    expect(src).toContain('if (inFlightRefresh) {');
    expect(src).toContain('dividendsLoading');
    expect(src).toContain('dividendsError');
    expect(src).toContain('refreshDividends');
    expect(src).toContain('Promise.allSettled');
    expect(src).toContain('timeoutMs: 45000');
  });

  it('renders non-blocking dividend warning banner in default layout', () => {
    const src = fs.readFileSync(path.join(APP_DIR, 'layouts/default.vue'), 'utf8');
    expect(src).toContain('id="dividends-load-warning"');
    expect(src).toContain('id="dividends-retry-btn"');
    expect(src).toContain("t('div.partialError')");
  });

  it('switches display currency without calling refreshAll or reloading', () => {
    const layoutSrc = fs.readFileSync(path.join(APP_DIR, 'layouts/default.vue'), 'utf8');
    expect(layoutSrc).toContain("@click=\"switchCurrency('THB')\"");
    expect(layoutSrc).toContain("@click=\"switchCurrency('USD')\"");
    expect(layoutSrc).not.toContain("setCurrency('THB'); void refreshAll()");
    expect(layoutSrc).not.toContain("setCurrency('USD'); void refreshAll()");

    const dataSrc = fs.readFileSync(path.join(APP_DIR, 'composables/usePortfolioData.ts'), 'utf8');
    expect(dataSrc).toContain('convertHoldingsResponseCurrency');
    expect(dataSrc).toContain('convertDividendResponseCurrency');
    expect(dataSrc).toContain('convertAllocationResponseCurrency');
    expect(dataSrc).toContain('convertPerformanceResponseCurrency');
  });

  it('prevents initial and refresh zero-value flashes with fullscreen boot loader and pending guards', () => {
    const layoutSrc = fs.readFileSync(path.join(APP_DIR, 'layouts/default.vue'), 'utf8');
    expect(layoutSrc).toContain('v-if="!isAppReady"');
    expect(layoutSrc).toContain('variant="fullscreen"');
    expect(layoutSrc).toContain('isCloudDataPending');
    expect(layoutSrc).toContain("v-if=\"isAppReady && authState.portfolioSource === 'local'\"");

    const dataSrc = fs.readFileSync(path.join(APP_DIR, 'composables/usePortfolioData.ts'), 'utf8');
    expect(dataSrc).toContain('isCloudDataPending');
    expect(dataSrc).toContain('isDividendsPending');

    const dividendsSrc = fs.readFileSync(path.join(APP_DIR, 'pages/dividends.vue'), 'utf8');
    expect(dividendsSrc).toContain('isDividendsPending');
    expect(dividendsSrc).toContain('<LoadingScreen');

    const indexSrc = fs.readFileSync(path.join(APP_DIR, 'pages/index.vue'), 'utf8');
    expect(indexSrc).toContain('isDividendsPending');
  });
});
