import { describe, it, expect } from 'vitest';
import type { ClosedPortfolioPosition, PortfolioHoldingsResponse, PortfolioPosition } from '@sgsk-wealth/contracts';
import { filterAndSortClosedPositions, filterAndSortOpenPositions, filterHoldingsByTab } from '../holdings-filter.utils';

function makeOpenPos(overrides: Partial<PortfolioPosition>): PortfolioPosition {
  return {
    symbol: 'AAPL',
    displaySymbol: 'AAPL',
    name: 'Apple Inc.',
    nameTh: '',
    assetType: 'us-stock',
    assetTypeLabel: 'US Stocks',
    totalShares: 10,
    totalCost: 1000,
    averageCost: 100,
    currentPrice: 120,
    holdingValue: 1200,
    unrealizedPL: 200,
    unrealizedPLPercent: 20,
    currency: 'USD',
    originalCurrency: 'USD',
    hasPrice: true,
    lots: [],
    ...overrides,
  };
}

function makeClosedPos(overrides: Partial<ClosedPortfolioPosition>): ClosedPortfolioPosition {
  return {
    symbol: 'MSFT',
    displaySymbol: 'MSFT',
    name: 'Microsoft',
    nameTh: '',
    assetType: 'us-stock',
    assetTypeLabel: 'US Stocks',
    totalShares: 5,
    closedShares: 5,
    totalCost: 1000,
    totalProceeds: 1300,
    realizedPL: 300,
    realizedPLPercent: 30,
    averageBuyPrice: 200,
    averageSellPrice: 260,
    currency: 'USD',
    originalCurrency: 'USD',
    lots: [],
    ...overrides,
  };
}

describe('holdings-filter.utils', () => {
  it('filters open positions by localized/raw name, display symbol, and sorts by pl/symbol', () => {
    const positions = [
      makeOpenPos({ symbol: 'PTT.BK', displaySymbol: 'PTT', name: 'ปตท.', nameTh: 'ปตท.', totalCost: 3000, unrealizedPLPercent: 10 }),
      makeOpenPos({ symbol: 'AAPL', displaySymbol: 'AAPL', name: 'Apple Inc.', totalCost: 1000, unrealizedPLPercent: 35 }),
      makeOpenPos({ symbol: 'NVDA', displaySymbol: 'NVDA', name: 'NVIDIA Corp.', totalCost: 2000, unrealizedPLPercent: -5 }),
    ];
    const rawNames = new Map([['PTT.BK', 'PTT PCL']]);

    // Search via raw English name when localized name is Thai
    const matchedByRaw = filterAndSortOpenPositions(positions, rawNames, 'ptt pcl', 'totalCost', 'desc');
    expect(matchedByRaw.map((p) => p.symbol)).toEqual(['PTT.BK']);

    // Sort by PL descending
    const sortedByPl = filterAndSortOpenPositions(positions, rawNames, '', 'pl', 'desc');
    expect(sortedByPl.map((p) => p.symbol)).toEqual(['AAPL', 'PTT.BK', 'NVDA']);

    // Sort by symbol ascending
    const sortedBySym = filterAndSortOpenPositions(positions, rawNames, '', 'symbol', 'asc');
    expect(sortedBySym.map((p) => p.symbol)).toEqual(['AAPL', 'NVDA', 'PTT.BK']);
  });

  it('filters closed positions by asset class only on closed tab and sorts accurately', () => {
    const closed = [
      makeClosedPos({ symbol: 'AAPL', assetType: 'us-stock', realizedPL: 100, averageBuyPrice: 120 }),
      makeClosedPos({ symbol: 'AOT.BK', displaySymbol: 'AOT', assetType: 'thai-stock', realizedPL: 500, averageBuyPrice: 60 }),
    ];
    const rawNames = new Map<string, string>();

    const filteredClosedTab = filterAndSortClosedPositions(
      closed,
      rawNames,
      true,
      'thai-stock',
      '',
      'realizedPL',
      'desc',
    );
    expect(filteredClosedTab.map((c) => c.symbol)).toEqual(['AOT.BK']);

    // On non-closed tab, selectedClosedAssetType does not hide rows
    const unfilteredOnAllTab = filterAndSortClosedPositions(
      closed,
      rawNames,
      false,
      'thai-stock',
      '',
      'avgCost',
      'asc',
    );
    expect(unfilteredOnAllTab.map((c) => c.symbol)).toEqual(['AOT.BK', 'AAPL']);
  });

  it('filterHoldingsByTab returns unfiltered holdings for "all" and scopes positions and summary for specific tabs', () => {
    const baseHoldings: PortfolioHoldingsResponse = {
      currency: 'USD',
      exchangeRate: 35,
      tabId: 'all',
      summary: {
        totalInvested: 3000,
        totalValue: 3500,
        openInvested: 3000,
        closedInvested: 1500,
        totalUnrealizedPL: 500,
        totalUnrealizedPLPercent: 16.67,
        totalRealizedPL: 400,
        totalRealizedPLPercent: 26.67,
        totalReturn: 900,
        totalReturnPercent: 20,
      },
      openPositions: [
        makeOpenPos({ symbol: 'AAPL', assetType: 'us-stock', totalCost: 1000, holdingValue: 1200, unrealizedPL: 200 }),
        makeOpenPos({ symbol: 'PTT.BK', assetType: 'thai-stock', totalCost: 2000, holdingValue: 2300, unrealizedPL: 300 }),
      ],
      closedPositions: [
        makeClosedPos({ symbol: 'MSFT', assetType: 'us-stock', totalCost: 1000, totalProceeds: 1300, realizedPL: 300 }),
        makeClosedPos({ symbol: 'AOT.BK', assetType: 'thai-stock', totalCost: 500, totalProceeds: 600, realizedPL: 100 }),
      ],
      error: null,
    };

    expect(filterHoldingsByTab(baseHoldings, 'all')).toBe(baseHoldings);

    const usOnly = filterHoldingsByTab(baseHoldings, 'us-stock');
    expect(usOnly.tabId).toBe('us-stock');
    expect(usOnly.openPositions.map((p) => p.symbol)).toEqual(['AAPL']);
    expect(usOnly.closedPositions.map((p) => p.symbol)).toEqual(['MSFT']);
    expect(usOnly.summary.openInvested).toBe(1000);
    expect(usOnly.summary.totalInvested).toBe(1000);
    expect(usOnly.summary.totalValue).toBe(1200);
    expect(usOnly.summary.totalUnrealizedPL).toBe(200);
    expect(usOnly.summary.totalUnrealizedPLPercent).toBeCloseTo(20);
    expect(usOnly.summary.closedInvested).toBe(1000);
    expect(usOnly.summary.totalRealizedPL).toBe(300);
    expect(usOnly.summary.totalRealizedPLPercent).toBeCloseTo(30);
    expect(usOnly.summary.totalReturn).toBe(500);
    expect(usOnly.summary.totalReturnPercent).toBeCloseTo(25);

    const closedOnly = filterHoldingsByTab(baseHoldings, 'closed-position');
    expect(closedOnly.tabId).toBe('closed-position');
    expect(closedOnly.openPositions).toEqual([]);
    expect(closedOnly.closedPositions.map((p) => p.symbol)).toEqual(['MSFT', 'AOT.BK']);
    expect(closedOnly.summary.totalInvested).toBe(1500);
    expect(closedOnly.summary.closedInvested).toBe(1500);
    expect(closedOnly.summary.totalValue).toBe(0);
    expect(closedOnly.summary.totalRealizedPL).toBe(400);
  });
});
