import {
  type AppLang,
  type ClosedPortfolioPosition,
  type LocalTransaction,
  type PortfolioHoldingLot,
  type PortfolioHoldingsResponse,
  type PortfolioPosition,
  type PortfolioSummary,
  type PriceData,
} from '@sgsk-wealth/contracts';
import {
  convertCurrency,
  displaySymbol,
  getAssetType,
  getAssetTypeLabel,
  getSymbolName,
} from '../format.utils';
import {
  DEFAULT_FX_RATE,
  processLocalTransactionsFifo,
  type LocalFifoResult,
} from './fifo-engine';

export function buildLocalHoldingsResponse(
  transactions: LocalTransaction[],
  tabId: string = 'all',
  currency: 'USD' | 'THB' = 'THB',
  pricesMap: Map<string, PriceData> = new Map(),
  exchangeRate: number = DEFAULT_FX_RATE,
  lang: AppLang = 'en',
  precomputedFifo?: LocalFifoResult
): PortfolioHoldingsResponse {
  const rate = exchangeRate > 0 ? exchangeRate : DEFAULT_FX_RATE;
  const { openSummaries, closedSummaries, transactionSummaries } =
    precomputedFifo ?? processLocalTransactionsFifo(transactions);

  const isClosedTab = tabId === 'closed-position';
  const isAllTab = tabId === 'all';

  const filteredOpen = isClosedTab
    ? []
    : isAllTab
      ? openSummaries
      : openSummaries.filter((s) => getAssetType(s.assetType, s.symbol) === tabId);

  const filteredClosed = isAllTab || isClosedTab
    ? closedSummaries
    : closedSummaries.filter((s) => getAssetType(s.assetType, s.symbol) === tabId);

  let openInvested = 0;
  let totalValue = 0;

  const openPositions: PortfolioPosition[] = filteredOpen.map((s) => {
    const pd = pricesMap.get(s.symbol);
    const hasPrice = Boolean(pd && pd.price > 0);
    const liveNativePrice = hasPrice && pd ? pd.price : s.averageCost;
    const priceOrigCurrency = hasPrice && pd?.currency ? pd.currency : s.currency;

    const currentPrice = convertCurrency(liveNativePrice, priceOrigCurrency, currency, rate);
    const totalCost = convertCurrency(s.totalCost, s.currency, currency, rate);
    const averageCost = s.totalShares > 0 ? totalCost / s.totalShares : 0;
    const holdingValue = s.totalShares * currentPrice;
    const unrealizedPL = holdingValue - totalCost;
    const unrealizedPLPercent = totalCost > 0 ? (unrealizedPL / totalCost) * 100 : 0;

    openInvested += totalCost;
    totalValue += holdingValue;

    const lots: PortfolioHoldingLot[] = s.lots.map((lot) => {
      const lotCost = convertCurrency(lot.totalCost, s.currency, currency, rate);
      const lotCostBasis = lot.quantity > 0 ? lotCost / lot.quantity : 0;
      const lotVal = lot.quantity * currentPrice;
      const lotPL = lotVal - lotCost;
      const lotPLPct = lotCost > 0 ? (lotPL / lotCost) * 100 : 0;
      return {
        purchaseDate: lot.purchaseDate,
        quantity: lot.quantity,
        costBasis: lotCostBasis,
        totalCost: lotCost,
        currentPrice,
        holdingValue: lotVal,
        unrealizedPL: lotPL,
        unrealizedPLPercent: lotPLPct,
        assetType: s.assetType,
        currency,
        originalCostBasis: lot.costBasis,
        originalCurrency: s.currency,
        note: lot.note,
      };
    });

    return {
      symbol: s.symbol,
      displaySymbol: displaySymbol(s.symbol),
      name: getSymbolName(s.symbol, pd?.name || '', lang, pd?.nameTh || '', s.assetType) || displaySymbol(s.symbol),
      nameTh: pd?.nameTh || '',
      assetType: s.assetType,
      assetTypeLabel: getAssetTypeLabel(s.assetType, s.symbol, lang),
      totalShares: s.totalShares,
      totalCost,
      averageCost,
      currentPrice,
      holdingValue,
      unrealizedPL,
      unrealizedPLPercent,
      currency,
      originalCurrency: s.currency,
      hasPrice,
      lots,
      employeeContribution: s.employeeContribution,
      employeeEarnings: s.employeeEarnings,
      employerMatching: s.employerMatching,
      employerEarnings: s.employerEarnings,
      pvdFundName: s.pvdFundName,
      pvdAmcName: s.pvdAmcName,
    };
  });

  let closedInvested = 0;
  let totalRealizedPL = 0;

  const closedPositions: ClosedPortfolioPosition[] = filteredClosed.map((c) => {
    const pd = pricesMap.get(c.symbol);
    const totalCost = convertCurrency(c.totalCost, c.currency, currency, rate);
    const totalProceeds = convertCurrency(c.totalProceeds, c.currency, currency, rate);
    const realizedPL = totalProceeds - totalCost;
    const realizedPLPercent = totalCost > 0 ? (realizedPL / totalCost) * 100 : 0;

    closedInvested += totalCost;
    totalRealizedPL += realizedPL;

    return {
      symbol: c.symbol,
      displaySymbol: displaySymbol(c.symbol),
      name: getSymbolName(c.symbol, pd?.name || '', lang, pd?.nameTh || '', c.assetType) || displaySymbol(c.symbol),
      nameTh: pd?.nameTh || '',
      assetType: c.assetType,
      assetTypeLabel: getAssetTypeLabel(c.assetType, c.symbol, lang),
      totalShares: 0,
      closedShares: c.closedShares,
      totalCost,
      totalProceeds,
      realizedPL,
      realizedPLPercent,
      averageBuyPrice: c.closedShares > 0 ? totalCost / c.closedShares : 0,
      averageSellPrice: c.closedShares > 0 ? totalProceeds / c.closedShares : 0,
      currency,
      originalCurrency: c.currency,
      lots: c.lots.map((l) => ({
        ...l,
        costBasis: convertCurrency(l.costBasis, l.currency, currency, rate),
        sellPrice: convertCurrency(l.sellPrice, l.currency, currency, rate),
        totalCost: convertCurrency(l.totalCost, l.currency, currency, rate),
        totalProceeds: convertCurrency(l.totalProceeds, l.currency, currency, rate),
        realizedPL: convertCurrency(l.realizedPL, l.currency, currency, rate),
        currency,
      })),
    };
  });

  const totalUnrealizedPL = totalValue - openInvested;
  const totalUnrealizedPLPercent = openInvested > 0 ? (totalUnrealizedPL / openInvested) * 100 : 0;
  const totalRealizedPLPercent = closedInvested > 0 ? (totalRealizedPL / closedInvested) * 100 : 0;
  const totalInvested = isClosedTab ? closedInvested : openInvested;
  const totalReturn = totalUnrealizedPL + totalRealizedPL;
  const denom = openInvested + closedInvested;
  const totalReturnPercent = denom > 0 ? (totalReturn / denom) * 100 : 0;

  const summary: PortfolioSummary = {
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
  };

  return {
    currency,
    exchangeRate: transactions.length > 0 ? rate : exchangeRate > 0 ? exchangeRate : 0,
    tabId,
    summary,
    openPositions,
    closedPositions,
    transactionSummaries,
    rawTransactions: transactions,
    error: null,
  };
}
