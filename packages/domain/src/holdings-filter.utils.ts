import type { ClosedPortfolioPosition, PortfolioHoldingsResponse, PortfolioPosition } from '@sgsk-wealth/contracts';
import { getAssetType } from './format.utils';

export type HoldingsSortDirection = 'asc' | 'desc';

export function filterAndSortOpenPositions(
  positions: readonly PortfolioPosition[],
  rawNameBySymbol: ReadonlyMap<string, string>,
  searchQuery: string,
  sortField: string,
  sortDirection: HoldingsSortDirection,
): PortfolioPosition[] {
  const query = searchQuery.trim().toUpperCase();
  const list = query
    ? positions.filter(
        (s) =>
          s.symbol.toUpperCase().includes(query) ||
          s.displaySymbol.toUpperCase().includes(query) ||
          s.name.toUpperCase().includes(query) ||
          (s.nameTh || '').toUpperCase().includes(query) ||
          (rawNameBySymbol.get(s.symbol) || '').toUpperCase().includes(query),
      )
    : [...positions];

  const dir = sortDirection === 'asc' ? 1 : -1;

  list.sort((a, b) => {
    if (sortField === 'symbol') {
      const va = a.symbol;
      const vb = b.symbol;
      return dir * (va < vb ? -1 : va > vb ? 1 : 0);
    }

    let va = a.totalCost;
    let vb = b.totalCost;
    switch (sortField) {
      case 'totalCost':
        va = a.totalCost;
        vb = b.totalCost;
        break;
      case 'avgCost':
        va = a.averageCost;
        vb = b.averageCost;
        break;
      case 'holdingValue':
        va = a.holdingValue;
        vb = b.holdingValue;
        break;
      case 'pl':
        va = a.unrealizedPLPercent;
        vb = b.unrealizedPLPercent;
        break;
      default:
        va = a.totalCost;
        vb = b.totalCost;
        break;
    }

    return dir * (va - vb);
  });

  return list;
}

export function filterAndSortClosedPositions(
  positions: readonly ClosedPortfolioPosition[],
  rawNameBySymbol: ReadonlyMap<string, string>,
  isClosedTab: boolean,
  selectedAssetType: string,
  searchQuery: string,
  sortField: string,
  sortDirection: HoldingsSortDirection,
): ClosedPortfolioPosition[] {
  let list = [...positions];

  if (isClosedTab && selectedAssetType !== 'all') {
    list = list.filter((s) => getAssetType(s.assetType, s.symbol) === selectedAssetType);
  }

  const query = searchQuery.trim().toUpperCase();
  if (query) {
    list = list.filter(
      (s) =>
        s.symbol.toUpperCase().includes(query) ||
        s.displaySymbol.toUpperCase().includes(query) ||
        s.name.toUpperCase().includes(query) ||
        (s.nameTh || '').toUpperCase().includes(query) ||
        (rawNameBySymbol.get(s.symbol) || '').toUpperCase().includes(query),
    );
  }

  const dir = sortDirection === 'asc' ? 1 : -1;

  list.sort((a, b) => {
    if (sortField === 'symbol') {
      const va = a.symbol;
      const vb = b.symbol;
      return dir * (va < vb ? -1 : va > vb ? 1 : 0);
    }

    let va = a.realizedPL;
    let vb = b.realizedPL;
    switch (sortField) {
      case 'totalCost':
        va = a.totalCost;
        vb = b.totalCost;
        break;
      case 'avgCost':
        va = a.averageBuyPrice;
        vb = b.averageBuyPrice;
        break;
      case 'holdingValue':
      case 'totalProceeds':
        va = a.totalProceeds;
        vb = b.totalProceeds;
        break;
      case 'realizedPL':
        va = a.realizedPL;
        vb = b.realizedPL;
        break;
      case 'pl':
        va = a.realizedPLPercent;
        vb = b.realizedPLPercent;
        break;
      case 'totalShares':
      case 'closedShares':
        va = a.closedShares;
        vb = b.closedShares;
        break;
      default:
        va = a.realizedPL;
        vb = b.realizedPL;
        break;
    }

    return dir * (va - vb);
  });

  return list;
}

/**
 * Derive a tab-scoped PortfolioHoldingsResponse from an unfiltered holdings response.
 */
export function filterHoldingsByTab(
  holdings: PortfolioHoldingsResponse,
  tabId: string = 'all',
): PortfolioHoldingsResponse {
  if (!tabId || tabId === 'all') {
    return holdings;
  }

  const isClosedTab = tabId === 'closed-position';
  const openPositions = isClosedTab
    ? []
    : holdings.openPositions.filter((p) => getAssetType(p.assetType, p.symbol) === tabId);
  const closedPositions = isClosedTab
    ? holdings.closedPositions
    : holdings.closedPositions.filter((p) => getAssetType(p.assetType, p.symbol) === tabId);

  const openInvested = openPositions.reduce((acc, p) => acc + p.totalCost, 0);
  const totalValue = openPositions.reduce((acc, p) => acc + p.holdingValue, 0);
  const closedInvested = closedPositions.reduce((acc, p) => acc + p.totalCost, 0);
  const totalRealizedPL = closedPositions.reduce((acc, p) => acc + p.realizedPL, 0);

  const totalUnrealizedPL = totalValue - openInvested;
  const totalUnrealizedPLPercent = openInvested > 0 ? (totalUnrealizedPL / openInvested) * 100 : 0;
  const totalRealizedPLPercent = closedInvested > 0 ? (totalRealizedPL / closedInvested) * 100 : 0;
  const totalInvested = isClosedTab ? closedInvested : openInvested;
  const totalReturn = totalUnrealizedPL + totalRealizedPL;
  const denom = openInvested + closedInvested;
  const totalReturnPercent = denom > 0 ? (totalReturn / denom) * 100 : 0;

  return {
    ...holdings,
    tabId,
    summary: {
      totalInvested,
      totalValue,
      openInvested,
      closedInvested,
      totalUnrealizedPL,
      totalUnrealizedPLPercent,
      totalRealizedPL,
      totalRealizedPLPercent,
      totalReturn,
      totalReturnPercent,
    },
    openPositions,
    closedPositions,
  };
}
