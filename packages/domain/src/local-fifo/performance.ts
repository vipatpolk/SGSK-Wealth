import {
  type AppLang,
  type AssetClassPerformance,
  type LocalTransaction,
  type PortfolioHoldingsResponse,
  type PortfolioPerformanceResponse,
  type PriceData,
  type SymbolPerformance,
} from '@sgsk-wealth/contracts';
import { getAssetTypeLabel } from '../format.utils';
import { DEFAULT_FX_RATE, parseSortDate } from './fifo-engine';
import { buildLocalHoldingsResponse } from './holdings';

export function buildLocalPerformanceResponse(
  transactions: LocalTransaction[],
  timeframe: string = 'ALL',
  startDate: string = '',
  endDate: string = '',
  currency: 'USD' | 'THB' = 'THB',
  pricesMap: Map<string, PriceData> = new Map(),
  exchangeRate: number = DEFAULT_FX_RATE,
  lang: AppLang = 'en',
  precomputedHoldings?: PortfolioHoldingsResponse
): PortfolioPerformanceResponse {
  const rate = exchangeRate > 0 ? exchangeRate : DEFAULT_FX_RATE;
  const start = parseSortDate(startDate);
  const end = parseSortDate(endDate);
  const filteredTxs =
    !start && !end
      ? transactions
      : transactions.filter((tx) => {
          const d = parseSortDate(tx.date);
          if (start && d < start) return false;
          if (end && d > end) return false;
          return true;
        });

  if (filteredTxs.length === 0) {
    return {
      timeframe,
      startDate,
      endDate,
      currency,
      exchangeRate: transactions.length > 0 ? rate : exchangeRate > 0 ? exchangeRate : 0,
      summary: {
        totalInvested: 0,
        totalValue: 0,
        openInvested: 0,
        closedInvested: 0,
        totalUnrealizedPL: 0,
        totalUnrealizedPLPercent: 0,
        totalRealizedPL: 0,
        totalRealizedPLPercent: 0,
        totalReturn: 0,
        totalReturnPercent: 0,
      },
      assetTypePerformance: [],
      topGainers: [],
      topLosers: [],
      symbolPerformance: [],
      error: null,
    };
  }

  const holdings =
    !start && !end && precomputedHoldings
      ? precomputedHoldings
      : buildLocalHoldingsResponse(filteredTxs, 'all', currency, pricesMap, rate, lang);

  interface SymbolAcc {
    symbol: string;
    displaySymbol: string;
    name: string;
    nameTh?: string;
    assetType: string;
    assetTypeLabel: string;
    hasOpen: boolean;
    hasClosed: boolean;
    investedCost: number;
    currentValue: number;
    unrealizedPL: number;
    realizedPL: number;
    hasPrice: boolean;
  }

  const symAcc = new Map<string, SymbolAcc>();
  for (const pos of holdings.openPositions) {
    symAcc.set(pos.symbol, {
      symbol: pos.symbol,
      displaySymbol: pos.displaySymbol,
      name: pos.name,
      nameTh: pos.nameTh,
      assetType: pos.assetType,
      assetTypeLabel: pos.assetTypeLabel,
      hasOpen: true,
      hasClosed: false,
      investedCost: pos.totalCost,
      currentValue: pos.holdingValue,
      unrealizedPL: pos.unrealizedPL,
      realizedPL: 0,
      hasPrice: pos.hasPrice,
    });
  }

  for (const closed of holdings.closedPositions) {
    const existing = symAcc.get(closed.symbol);
    if (existing) {
      existing.hasClosed = true;
      existing.investedCost += closed.totalCost;
      existing.realizedPL += closed.realizedPL;
    } else {
      symAcc.set(closed.symbol, {
        symbol: closed.symbol,
        displaySymbol: closed.displaySymbol,
        name: closed.name,
        nameTh: closed.nameTh,
        assetType: closed.assetType,
        assetTypeLabel: closed.assetTypeLabel,
        hasOpen: false,
        hasClosed: true,
        investedCost: closed.totalCost,
        currentValue: 0,
        unrealizedPL: 0,
        realizedPL: closed.realizedPL,
        hasPrice: false,
      });
    }
  }

  const classMap = new Map<string, AssetClassPerformance>();
  const symbolPerformance: SymbolPerformance[] = [];

  for (const s of symAcc.values()) {
    const totalReturn = s.unrealizedPL + s.realizedPL;
    const totalReturnPercent = s.investedCost > 0 ? (totalReturn / s.investedCost) * 100 : 0;
    const status: SymbolPerformance['status'] =
      s.hasOpen && s.hasClosed ? 'BOTH' : s.hasOpen ? 'OPEN' : 'CLOSED';

    symbolPerformance.push({
      symbol: s.symbol,
      displaySymbol: s.displaySymbol,
      name: s.name,
      nameTh: s.nameTh,
      assetType: s.assetType,
      assetTypeLabel: s.assetTypeLabel,
      status,
      investedCost: s.investedCost,
      currentValue: s.currentValue,
      unrealizedPL: s.unrealizedPL,
      realizedPL: s.realizedPL,
      totalReturnAmount: totalReturn,
      totalReturn,
      totalReturnPercent,
      hasPrice: s.hasPrice,
    });

    const ac = classMap.get(s.assetType) || {
      assetType: s.assetType,
      label: getAssetTypeLabel(s.assetType, undefined, lang),
      investedCost: 0,
      currentValue: 0,
      unrealizedPL: 0,
      realizedPL: 0,
      totalReturn: 0,
      totalReturnPercent: 0,
      openSymbolCount: 0,
      closedSymbolCount: 0,
    };
    ac.investedCost += s.investedCost;
    ac.currentValue += s.currentValue;
    ac.unrealizedPL += s.unrealizedPL;
    ac.realizedPL += s.realizedPL;
    if (s.hasOpen) ac.openSymbolCount += 1;
    if (s.hasClosed) ac.closedSymbolCount += 1;
    classMap.set(s.assetType, ac);
  }

  const assetTypePerformance = [...classMap.values()]
    .map((ac) => {
      const totalReturn = ac.unrealizedPL + ac.realizedPL;
      return {
        ...ac,
        totalReturn,
        totalReturnPercent: ac.investedCost > 0 ? (totalReturn / ac.investedCost) * 100 : 0,
      };
    })
    .sort((a, b) => b.totalReturnPercent - a.totalReturnPercent);

  symbolPerformance.sort((a, b) => b.totalReturn - a.totalReturn);

  const topGainers = symbolPerformance
    .filter((s) => s.totalReturn > 0)
    .slice(0, 5);
  const topLosers = [...symbolPerformance]
    .filter((s) => s.totalReturn < 0)
    .sort((a, b) => a.totalReturn - b.totalReturn)
    .slice(0, 5);

  return {
    timeframe,
    startDate,
    endDate,
    currency,
    exchangeRate: rate,
    summary: holdings.summary,
    assetTypePerformance,
    topGainers,
    topLosers,
    symbolPerformance,
    error: null,
  };
}
