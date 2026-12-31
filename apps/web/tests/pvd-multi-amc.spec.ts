import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const WEB_ROOT = resolve(__dirname, '..');

describe('Multi-AMC PVD Web Integration', () => {
  it('PvdHoldings.vue groups policies by AMC, preserves E2E selectors, and disambiguates colliding symbols', () => {
    const src = readFileSync(resolve(WEB_ROOT, 'app/components/PvdHoldings.vue'), 'utf8');
    expect(src).toContain('const amcGroups = computed(');
    expect(src).toContain('class="pvd-amc-group');
    expect(src).toContain('domIdSuffix');
    expect(src).toContain(':id="`pvd-policy-${pol.domIdSuffix}`"');
    expect(src).toContain(':id="`btn-pvd-factsheet-${pol.domIdSuffix}`"');
    expect(src).toContain('p.pvdAmcName.toLowerCase().includes(q)');
    expect(src).toContain('class="pvd-policy-card');
    expect(src).toContain('class="pvd-pool-box emp');
    expect(src).toContain('class="pvd-pool-box empr');
    expect(src).toContain('md:grid-cols-[minmax(0,1fr)_auto]');
    expect(src).toContain('tabular-nums');
    expect(src).toContain('factsheet-icon-btn');
    expect(src).not.toContain("{{ t('factsheet.viewBtn') }}");
  });

  it('FundFactsheetModal.vue accepts fundName prop and sends fund_name query parameter', () => {
    const src = readFileSync(resolve(WEB_ROOT, 'app/components/FundFactsheetModal.vue'), 'utf8');
    expect(src).toContain('fundName?: string');
    expect(src).toContain('fund_name: props.fundName');
    expect(src).toContain('[props.open, props.symbol, props.fundName]');
  });

  it('holdings.vue and index.vue wire fundName to FundFactsheetModal', () => {
    const holdingsSrc = readFileSync(resolve(WEB_ROOT, 'app/pages/holdings.vue'), 'utf8');
    const indexSrc = readFileSync(resolve(WEB_ROOT, 'app/pages/index.vue'), 'utf8');
    expect(holdingsSrc).toContain(':fund-name="factsheetTarget?.fundName"');
    expect(indexSrc).toContain(':fund-name="factsheetTarget?.fundName"');
    expect(indexSrc).toContain('fundName: pvd.pvdFundName');
    expect(indexSrc).toContain(':fund-name="pvd.pvdFundName"');
    expect(indexSrc).toContain('const pvdAmcGroups = computed(');
    expect(indexSrc).toContain('class="dash-pvd-amc-group');
  });

  it('SymbolIcon.vue forwards asset_type and fund_name to /icon/{symbol}', () => {
    const iconSrc = readFileSync(resolve(WEB_ROOT, 'app/components/SymbolIcon.vue'), 'utf8');
    const modalSrc = readFileSync(resolve(WEB_ROOT, 'app/components/FundFactsheetModal.vue'), 'utf8');
    expect(iconSrc).toContain('fundName?: string');
    expect(iconSrc).toContain("params.set('asset_type', props.assetType)");
    expect(iconSrc).toContain("params.set('fund_name', props.fundName)");
    expect(modalSrc).toContain(':fund-name="fundName"');
  });
});
