import type { PortfolioDividendResponse, PortfolioSummary } from '@sgsk-wealth/contracts';
import { describe, expect, it } from 'vitest';
import {
  buildSymbolNetDividendsMap,
  calculateSymbolReturnWithDividend,
  calculateTotalReturnWithDividend,
} from '../performance-return.utils';

function makeSummary(overrides: Partial<PortfolioSummary> = {}): PortfolioSummary {
  return {
    totalInvested: 100_000,
    totalValue: 115_000,
    openInvested: 100_000,
    closedInvested: 0,
    totalUnrealizedPL: 15_000,
    totalUnrealizedPLPercent: 15,
    totalRealizedPL: 0,
    totalRealizedPLPercent: 0,
    totalReturn: 15_000,
    totalReturnPercent: 15,
    ...overrides,
  };
}

function makeDividends(overrides: Partial<PortfolioDividendResponse> = {}): PortfolioDividendResponse {
  return {
    currency: 'THB',
    exchangeRate: 34.5,
    totalGrossDividends: 10_000,
    totalNetDividends: 9_000,
    totalWithholdingTax: 1_000,
    effectiveTaxRate: 10,
    projectedAnnualDividends: 9_000,
    portfolioDividendYield: 3,
    portfolioYieldOnCost: 4,
    annualDividends: [],
    monthlyDividends: [],
    assetTypeSummaries: [],
    symbolSummaries: [],
    records: [
      {
        id: 'd1',
        symbol: 'PTT.BK',
        displaySymbol: 'PTT',
        date: '2025-12-15',
        assetType: 'TH_STOCK',
        assetTypeLabel: 'Thai Stock',
        shares: 100,
        dividendPerShare: 20,
        grossAmount: 2_000,
        withholdingTax: 200,
        withholdingTaxRate: 10,
        netAmount: 1_800,
        currency: 'THB',
        convertedNetAmount: 1_800,
        convertedGrossAmount: 2_000,
        convertedWithholdingTax: 200,
      },
      {
        id: 'd2',
        symbol: 'AAPL',
        displaySymbol: 'AAPL',
        date: '2026-03-01',
        assetType: 'US_STOCK',
        assetTypeLabel: 'US Stock',
        shares: 10,
        dividendPerShare: 10,
        grossAmount: 100,
        withholdingTax: 15,
        withholdingTaxRate: 15,
        netAmount: 85,
        currency: 'USD',
        convertedNetAmount: 3_200,
        convertedGrossAmount: 3_765,
        convertedWithholdingTax: 565,
      },
      {
        id: 'd3',
        symbol: 'PTT.BK',
        displaySymbol: 'PTT',
        date: '2026-06-30',
        assetType: 'TH_STOCK',
        assetTypeLabel: 'Thai Stock',
        shares: 200,
        dividendPerShare: 22,
        grossAmount: 4_444,
        withholdingTax: 444,
        withholdingTaxRate: 10,
        netAmount: 4_000,
        currency: 'THB',
        convertedNetAmount: 4_000,
        convertedGrossAmount: 4_444,
        convertedWithholdingTax: 444,
      },
    ],
    error: null,
    ...overrides,
  };
}

describe('calculateTotalReturnWithDividend', () => {
  it('uses totalNetDividends for ALL timeframe when startDate and endDate are empty', () => {
    const res = calculateTotalReturnWithDividend(makeSummary(), makeDividends());
    expect(res.netDividends).toBe(9_000);
    expect(res.totalReturnWithDividend).toBe(24_000);
    expect(res.totalReturnWithDividendPercent).toBeCloseTo(24, 6);
  });

  it('filters dividend records inclusively when startDate and endDate are provided', () => {
    const res = calculateTotalReturnWithDividend(
      makeSummary(),
      makeDividends(),
      '2026-03-01',
      '2026-06-30',
    );
    expect(res.netDividends).toBe(7_200);
    expect(res.totalReturnWithDividend).toBe(22_200);
    expect(res.totalReturnWithDividendPercent).toBeCloseTo(22.2, 6);
  });

  it('offsets negative capital return with positive net dividends', () => {
    const res = calculateTotalReturnWithDividend(
      makeSummary({ totalReturn: -5_000, totalReturnPercent: -5 }),
      makeDividends(),
    );
    expect(res.totalReturnWithDividend).toBe(4_000);
    expect(res.totalReturnWithDividendPercent).toBeCloseTo(4, 6);
  });

  it('returns 0 percent safely when totalInvested is 0', () => {
    const res = calculateTotalReturnWithDividend(
      makeSummary({ totalInvested: 0, totalReturn: 0 }),
      makeDividends(),
    );
    expect(res.netDividends).toBe(9_000);
    expect(res.totalReturnWithDividend).toBe(9_000);
    expect(res.totalReturnWithDividendPercent).toBe(0);
  });

  it('handles null/undefined summary and dividends safely', () => {
    const res = calculateTotalReturnWithDividend(null, undefined);
    expect(res).toEqual({
      netDividends: 0,
      totalReturnWithDividend: 0,
      totalReturnWithDividendPercent: 0,
    });
  });
});

describe('buildSymbolNetDividendsMap & calculateSymbolReturnWithDividend', () => {
  it('uses symbolSummaries for ALL timeframe and falls back to records when symbolSummaries is empty', () => {
    const divs = makeDividends({
      symbolSummaries: [
        {
          symbol: 'PTT.BK',
          displaySymbol: 'PTT',
          name: 'PTT',
          assetType: 'TH_STOCK',
          assetTypeLabel: 'Thai Stock',
          currency: 'THB',
          totalGrossDividends: 6444,
          totalNetDividends: 5800,
          totalWithholdingTax: 644,
          convertedNetDividends: 5800,
          convertedGrossDividends: 6444,
          convertedWithholdingTax: 644,
          dividendCount: 2,
          firstDividendDate: '2025-12-15',
          lastDividendDate: '2026-06-30',
          currentShares: 200,
          currentCostBasis: 100,
          currentValue: 22000,
          trailingAnnualDPS: 22,
          currentYieldPercent: 3,
          yieldOnCostPercent: 4,
          projectedAnnualIncome: 4000,
          recentDistributions: [],
        },
      ],
    });
    const mapFromSummaries = buildSymbolNetDividendsMap(divs);
    expect(mapFromSummaries.get('PTT.BK')).toBe(5800);
    expect(mapFromSummaries.has('AAPL')).toBe(false);

    const mapFromRecords = buildSymbolNetDividendsMap(makeDividends());
    expect(mapFromRecords.get('PTT.BK')).toBe(5800);
    expect(mapFromRecords.get('AAPL')).toBe(3200);
  });

  it('filters records inclusively by date range and matches symbols case-insensitively', () => {
    const map = buildSymbolNetDividendsMap(makeDividends(), '2026-03-01', '2026-06-30');
    expect(map.get('PTT.BK')).toBe(4000);
    expect(map.get('AAPL')).toBe(3200);

    const res = calculateSymbolReturnWithDividend(
      { symbol: 'ptt.bk', investedCost: 20_000, totalReturn: 1_000, totalReturnAmount: 1_000 },
      map,
    );
    expect(res.netDividends).toBe(4000);
    expect(res.totalReturnWithDividend).toBe(5000);
    expect(res.totalReturnWithDividendPercent).toBeCloseTo(25, 6);
  });

  it('handles zero investedCost and missing symbol dividends safely', () => {
    const map = buildSymbolNetDividendsMap(makeDividends());
    const noDiv = calculateSymbolReturnWithDividend(
      { symbol: 'NVDA', investedCost: 10_000, totalReturn: 2_500, totalReturnAmount: 2_500 },
      map,
    );
    expect(noDiv).toEqual({
      netDividends: 0,
      totalReturnWithDividend: 2_500,
      totalReturnWithDividendPercent: 25,
    });

    const zeroCost = calculateSymbolReturnWithDividend(
      { symbol: 'AAPL', investedCost: 0, totalReturn: 0, totalReturnAmount: 0 },
      map,
    );
    expect(zeroCost.netDividends).toBe(3200);
    expect(zeroCost.totalReturnWithDividend).toBe(3200);
    expect(zeroCost.totalReturnWithDividendPercent).toBe(0);
  });
});
