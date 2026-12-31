import {
  DEFAULT_USER_SETTINGS,
  type AppLang,
  type CurrencyExposure,
  type HoldingConcentration,
  type LocalTransaction,
  type PortfolioAllocationResponse,
  type PortfolioHoldingsResponse,
  type PriceData,
  type RebalanceRecommendation,
  type TargetAllocation,
} from '@sgsk-wealth/contracts';
import { getAssetTypeLabel } from '../format.utils';
import { DEFAULT_FX_RATE } from './fifo-engine';
import { buildLocalHoldingsResponse } from './holdings';

export function buildLocalAllocationResponse(
  transactions: LocalTransaction[],
  targetAllocation?: TargetAllocation,
  currency: 'USD' | 'THB' = 'THB',
  pricesMap: Map<string, PriceData> = new Map(),
  exchangeRate: number = DEFAULT_FX_RATE,
  lang: AppLang = 'en',
  precomputedHoldings?: PortfolioHoldingsResponse
): PortfolioAllocationResponse {
  const rate = exchangeRate > 0 ? exchangeRate : DEFAULT_FX_RATE;
  const holdings =
    precomputedHoldings ?? buildLocalHoldingsResponse(transactions, 'all', currency, pricesMap, rate, lang);

  if (holdings.openPositions.length === 0) {
    return {
      currency,
      exchangeRate: transactions.length > 0 ? rate : exchangeRate > 0 ? exchangeRate : 0,
      totalPortfolioValue: 0,
      recommendations: [],
      currencyExposure: { usd: 0, thb: 0, usdPercent: 0, thbPercent: 0 },
      holdingsConcentration: [],
      error: null,
    };
  }

  const classTotals = new Map<string, number>();
  let totalPortfolioValue = 0;
  let usd = 0;
  let thb = 0;

  for (const pos of holdings.openPositions) {
    totalPortfolioValue += pos.holdingValue;
    classTotals.set(pos.assetType, (classTotals.get(pos.assetType) || 0) + pos.holdingValue);

    const origCurrency = (pos.originalCurrency || 'USD').toUpperCase();
    if (origCurrency === 'USD' || origCurrency === 'USDT') {
      usd += pos.holdingValue;
    } else if (origCurrency === 'THB') {
      thb += pos.holdingValue;
    }
  }

  const exposureTotal = usd + thb;
  const currencyExposure: CurrencyExposure = {
    usd,
    thb,
    usdPercent: exposureTotal > 0 ? (usd / exposureTotal) * 100 : 0,
    thbPercent: exposureTotal > 0 ? (thb / exposureTotal) * 100 : 0,
  };

  const holdingsConcentration: HoldingConcentration[] = holdings.openPositions
    .map((pos) => {
      const classVal = classTotals.get(pos.assetType) || 0;
      return {
        symbol: pos.symbol,
        displaySymbol: pos.displaySymbol,
        name: pos.name,
        nameTh: pos.nameTh,
        assetType: pos.assetType,
        value: pos.holdingValue,
        portfolioPercent: totalPortfolioValue > 0 ? (pos.holdingValue / totalPortfolioValue) * 100 : 0,
        classPercent: classVal > 0 ? (pos.holdingValue / classVal) * 100 : 0,
      };
    })
    .sort((a, b) => b.value - a.value);

  const mergedTargets: TargetAllocation = {
    ...DEFAULT_USER_SETTINGS.targetAllocations,
    ...targetAllocation,
  };
  const defaultKeys = Object.keys(DEFAULT_USER_SETTINGS.targetAllocations);
  const extraKeys = Object.keys({
    ...Object.fromEntries(classTotals.entries()),
    ...mergedTargets,
  }).filter((k) => !defaultKeys.includes(k));
  const orderedKeys = [...defaultKeys, ...extraKeys];

  const recommendations: RebalanceRecommendation[] = orderedKeys.map((assetType) => {
    const currentValue = classTotals.get(assetType) || 0;
    const actualPercent = totalPortfolioValue > 0 ? (currentValue / totalPortfolioValue) * 100 : 0;
    const targetPercent = mergedTargets[assetType] || 0;
    const targetValue = (targetPercent / 100) * totalPortfolioValue;
    const rebalanceAmount = targetValue - currentValue;
    const deviationPercent = actualPercent - targetPercent;
    const action: RebalanceRecommendation['action'] =
      Math.abs(rebalanceAmount) < 0.01 ? 'BALANCED' : rebalanceAmount > 0 ? 'BUY' : 'SELL';

    return {
      assetType,
      label: getAssetTypeLabel(assetType, undefined, lang),
      currentValue,
      actualPercent,
      targetPercent,
      rebalanceAmount,
      deviationPercent,
      action,
    };
  });

  return {
    currency,
    exchangeRate: rate,
    totalPortfolioValue,
    recommendations,
    currencyExposure,
    holdingsConcentration,
    error: null,
  };
}
