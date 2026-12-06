import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';

const APP_DIR = path.resolve(__dirname, '../app');

describe('Holdings asset-type filter isolation', () => {
  it('keeps usePortfolioData unfiltered and free of global activeTab state', () => {
    const src = fs.readFileSync(path.join(APP_DIR, 'composables/usePortfolioData.ts'), 'utf8');
    expect(src).not.toContain('active-asset-tab');
    expect(src).not.toContain('activeTab');
    expect(src).toContain("buildLocalHoldingsResponse(\n      transactions.value,\n      'all',");
    expect(src).toContain("query: { tab_id: 'all', currency: curr }");
    expect(src).toContain("query: { tab_id: 'all', currency: settings.value.currency }");
  });

  it('scopes activeTab locally in holdings.vue and derives tabHoldings via filterHoldingsByTab', () => {
    const src = fs.readFileSync(path.join(APP_DIR, 'pages/holdings.vue'), 'utf8');
    expect(src).toContain("const activeTab = ref<string>('all');");
    expect(src).toContain('filterHoldingsByTab');
    expect(src).toContain('const tabHoldings = computed(() => filterHoldingsByTab(holdings.value, activeTab.value));');
    expect(src).toContain("activeTab.value = typeof tab === 'string' && tab ? tab : 'all';");
    expect(src).not.toContain('watch(activeTab');
    expect(src).toContain('for (const p of holdings.value.openPositions) {\n    counts[p.assetType]');
  });
});
