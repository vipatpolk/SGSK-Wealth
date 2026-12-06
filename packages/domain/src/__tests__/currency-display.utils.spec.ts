import type {
  PortfolioAllocationResponse,
  PortfolioDividendResponse,
  PortfolioHoldingsResponse,
  PortfolioPerformanceResponse,
} from '@sgsk-wealth/contracts';
import { describe, expect, it } from 'vitest';
import {
  convertAllocationResponseCurrency,
  convertDividendResponseCurrency,
  convertHoldingsResponseCurrency,
  convertPerformanceResponseCurrency,
} from '../currency-display.utils';

const RATE = 35;

describe('currency-display.utils', () => {
  it('returns the exact same reference when response currency matches targetCurrency', () => {
    const holdings: PortfolioHoldingsResponse = {
      currency: 'THB',
      exchangeRate: RATE,
      tabId: 'all',
      summary: {
        totalInvested: 35_000,
        totalValue: 42_000,
        openInvested: 35_000,
        closedInvested: 0,
        totalUnrealizedPL: 7_000,
        totalUnrealizedPLPercent: 20,
        totalRealizedPL: 0,
        totalRealizedPLPercent: 0,
        totalReturn: 7_000,
        totalReturnPercent: 20,
      },
      openPositions: [],
      closedPositions: [],
      error: null,
    };

    expect(convertHoldingsResponseCurrency(holdings, 'THB')).toBe(holdings);
  });

  it('converts holdings THB -> USD without mutating original or native fields', () => {
    const holdings: PortfolioHoldingsResponse = {
      currency: 'THB',
      exchangeRate: RATE,
      tabId: 'all',
      summary: {
        totalInvested: 35_000,
        totalValue: 42_000,
        openInvested: 35_000,
        closedInvested: 0,
        totalUnrealizedPL: 7_000,
        totalUnrealizedPLPercent: 20,
        totalRealizedPL: 0,
        totalRealizedPLPercent: 0,
        totalReturn: 7_000,
        totalReturnPercent: 20,
      },
      openPositions: [
        {
          symbol: 'AAPL',
          displaySymbol: 'AAPL',
          name: 'Apple Inc.',
          assetType: 'us-stock',
          assetTypeLabel: 'US Stock',
          totalShares: 10,
          totalCost: 35_000,
          averageCost: 3_500,
          currentPrice: 4_200,
          holdingValue: 42_000,
          unrealizedPL: 7_000,
          unrealizedPLPercent: 20,
          currency: 'THB',
          originalCurrency: 'USD',
          hasPrice: true,
          lots: [
            {
              purchaseDate: '2026-01-01',
              quantity: 10,
              costBasis: 3_500,
              totalCost: 35_000,
              currentPrice: 4_200,
              holdingValue: 42_000,
              unrealizedPL: 7_000,
              unrealizedPLPercent: 20,
              assetType: 'us-stock',
              currency: 'THB',
              originalCostBasis: 100,
              originalCurrency: 'USD',
            },
          ],
        },
      ],
      closedPositions: [],
      error: null,
    };

    const usd = convertHoldingsResponseCurrency(holdings, 'USD');
    expect(usd.currency).toBe('USD');
    expect(usd.summary.totalInvested).toBeCloseTo(1_000, 6);
    expect(usd.summary.totalValue).toBeCloseTo(1_200, 6);
    expect(usd.summary.totalReturnPercent).toBe(20);
    expect(usd.openPositions[0]!.holdingValue).toBeCloseTo(1_200, 6);
    expect(usd.openPositions[0]!.originalCurrency).toBe('USD');
    expect(usd.openPositions[0]!.lots[0]!.originalCostBasis).toBe(100);
    // Original cached THB object remains untouched
    expect(holdings.currency).toBe('THB');
    expect(holdings.summary.totalInvested).toBe(35_000);
  });

  it('converts dividends THB -> USD while preserving native record amounts', () => {
    const div: PortfolioDividendResponse = {
      currency: 'THB',
      exchangeRate: RATE,
      totalGrossDividends: 3_500,
      totalNetDividends: 3_150,
      totalWithholdingTax: 350,
      effectiveTaxRate: 10,
      projectedAnnualDividends: 7_000,
      portfolioDividendYield: 3.5,
      portfolioYieldOnCost: 4.0,
      annualDividends: [
        {
          year: 2026,
          grossAmount: 3_500,
          netAmount: 3_150,
          withholdingTax: 350,
          byAssetType: { 'thai-stock': 3_150 },
          recordCount: 1,
          monthlyBreakdown: [
            {
              yearMonth: '2026-05',
              year: 2026,
              month: 5,
              grossAmount: 3_500,
              netAmount: 3_150,
              withholdingTax: 350,
              byAssetType: { 'thai-stock': 3_150 },
              recordCount: 1,
            },
          ],
        },
      ],
      monthlyDividends: [],
      assetTypeSummaries: [],
      symbolSummaries: [
        {
          symbol: 'PTT.BK',
          displaySymbol: 'PTT',
          name: 'PTT',
          assetType: 'thai-stock',
          assetTypeLabel: 'Thai Stock',
          currency: 'THB',
          totalGrossDividends: 3_500,
          totalNetDividends: 3_150,
          totalWithholdingTax: 350,
          convertedNetDividends: 3_150,
          convertedGrossDividends: 3_500,
          convertedWithholdingTax: 350,
          dividendCount: 1,
          firstDividendDate: '2026-05-01',
          lastDividendDate: '2026-05-01',
          currentShares: 100,
          currentCostBasis: 35_000,
          currentValue: 35_000,
          trailingAnnualDPS: 35,
          currentYieldPercent: 3.5,
          yieldOnCostPercent: 4.0,
          projectedAnnualIncome: 3_500,
          recentDistributions: [],
        },
      ],
      records: [
        {
          id: 'r1',
          symbol: 'PTT.BK',
          displaySymbol: 'PTT',
          date: '2026-05-01',
          assetType: 'thai-stock',
          assetTypeLabel: 'Thai Stock',
          shares: 100,
          dividendPerShare: 35,
          grossAmount: 3_500,
          withholdingTax: 350,
          withholdingTaxRate: 10,
          netAmount: 3_150,
          currency: 'THB',
          convertedNetAmount: 3_150,
          convertedGrossAmount: 3_500,
          convertedWithholdingTax: 350,
        },
      ],
      error: null,
    };

    const usd = convertDividendResponseCurrency(div, 'USD');
    expect(usd.currency).toBe('USD');
    expect(usd.totalNetDividends).toBeCloseTo(90, 6);
    expect(usd.projectedAnnualDividends).toBeCloseTo(200, 6);
    expect(usd.effectiveTaxRate).toBe(10);
    expect(usd.annualDividends[0]!.byAssetType['thai-stock']).toBeCloseTo(90, 6);
    expect(usd.symbolSummaries[0]!.convertedNetDividends).toBeCloseTo(90, 6);
    expect(usd.symbolSummaries[0]!.totalNetDividends).toBe(3_150);
    expect(usd.records[0]!.convertedNetAmount).toBeCloseTo(90, 6);
    expect(usd.records[0]!.netAmount).toBe(3_150);
  });

  it('converts allocation and performance responses while preserving exposure and percentages', () => {
    const alloc: PortfolioAllocationResponse = {
      currency: 'THB',
      exchangeRate: RATE,
      totalPortfolioValue: 70_000,
      recommendations: [
        {
          assetType: 'us-stock',
          label: 'US Stock',
          currentValue: 35_000,
          actualPercent: 50,
          targetPercent: 60,
          rebalanceAmount: 7_000,
          deviationPercent: -10,
          action: 'BUY',
        },
      ],
      currencyExposure: { usd: 1_000, thb: 35_000, usdPercent: 50, thbPercent: 50 },
      holdingsConcentration: [
        {
          symbol: 'AAPL',
          displaySymbol: 'AAPL',
          name: 'Apple',
          assetType: 'us-stock',
          value: 35_000,
          portfolioPercent: 50,
          classPercent: 100,
        },
      ],
      error: null,
    };

    const usdAlloc = convertAllocationResponseCurrency(alloc, 'USD');
    expect(usdAlloc.currency).toBe('USD');
    expect(usdAlloc.totalPortfolioValue).toBeCloseTo(2_000, 6);
    expect(usdAlloc.recommendations[0]!.rebalanceAmount).toBeCloseTo(200, 6);
    expect(usdAlloc.currencyExposure).toEqual(alloc.currencyExposure);
    expect(usdAlloc.holdingsConcentration[0]!.value).toBeCloseTo(1_000, 6);

    const perf: PortfolioPerformanceResponse = {
      timeframe: 'ALL',
      startDate: '',
      endDate: '',
      currency: 'THB',
      exchangeRate: RATE,
      summary: {
        totalInvested: 35_000,
        totalValue: 42_000,
        openInvested: 35_000,
        closedInvested: 0,
        totalUnrealizedPL: 7_000,
        totalUnrealizedPLPercent: 20,
        totalRealizedPL: 0,
        totalRealizedPLPercent: 0,
        totalReturn: 7_000,
        totalReturnPercent: 20,
      },
      assetTypePerformance: [
        {
          assetType: 'us-stock',
          label: 'US Stock',
          investedCost: 35_000,
          currentValue: 42_000,
          unrealizedPL: 7_000,
          realizedPL: 0,
          totalReturn: 7_000,
          totalReturnPercent: 20,
          openSymbolCount: 1,
          closedSymbolCount: 0,
        },
      ],
      topGainers: [],
      topLosers: [],
      symbolPerformance: [],
      error: null,
    };

    const usdPerf = convertPerformanceResponseCurrency(perf, 'USD');
    expect(usdPerf.currency).toBe('USD');
    expect(usdPerf.summary.totalReturn).toBeCloseTo(200, 6);
    expect(usdPerf.assetTypePerformance[0]!.currentValue).toBeCloseTo(1_200, 6);
  });
});
