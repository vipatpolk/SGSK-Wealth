import type {
  AppCurrency,
  AssetClassPerformance,
  AssetTypeDividendSummary,
  ClosedPortfolioPosition,
  DividendRecord,
  MonthlyDividendSummary,
  PortfolioAllocationResponse,
  PortfolioDividendResponse,
  PortfolioHoldingsResponse,
  PortfolioPerformanceResponse,
  PortfolioPosition,
  PortfolioSummary,
  SymbolDividendSummary,
  SymbolPerformance,
} from '@sgsk-wealth/contracts';
import { convertCurrency } from './format.utils';

function resolveRate(responseRate: number, fallbackRate: number): number {
  if (responseRate > 0) return responseRate;
  if (fallbackRate > 0) return fallbackRate;
  return 0;
}

function conv(val: number, from: string, to: AppCurrency, rate: number): number {
  return convertCurrency(val, from, to, rate);
}

function convOpt(val: number | undefined, from: string, to: AppCurrency, rate: number): number | undefined {
  return val === undefined ? undefined : convertCurrency(val, from, to, rate);
}

function convertSummary(s: PortfolioSummary, from: string, to: AppCurrency, rate: number): PortfolioSummary {
  return {
    ...s,
    totalInvested: conv(s.totalInvested, from, to, rate),
    totalValue: conv(s.totalValue, from, to, rate),
    openInvested: conv(s.openInvested, from, to, rate),
    closedInvested: conv(s.closedInvested, from, to, rate),
    totalUnrealizedPL: conv(s.totalUnrealizedPL, from, to, rate),
    totalRealizedPL: conv(s.totalRealizedPL, from, to, rate),
    totalReturn: conv(s.totalReturn, from, to, rate),
  };
}

export function convertHoldingsResponseCurrency(
  res: PortfolioHoldingsResponse,
  targetCurrency: AppCurrency,
  fallbackRate = 0,
): PortfolioHoldingsResponse {
  if (res.currency === targetCurrency) return res;
  const rate = resolveRate(res.exchangeRate, fallbackRate);
  if (rate <= 0) return res;
  const from = res.currency;

  const openPositions: PortfolioPosition[] = res.openPositions.map((p) => ({
    ...p,
    totalCost: conv(p.totalCost, from, targetCurrency, rate),
    averageCost: conv(p.averageCost, from, targetCurrency, rate),
    currentPrice: conv(p.currentPrice, from, targetCurrency, rate),
    holdingValue: conv(p.holdingValue, from, targetCurrency, rate),
    unrealizedPL: conv(p.unrealizedPL, from, targetCurrency, rate),
    currency: targetCurrency,
    lots: p.lots.map((lot) => ({
      ...lot,
      costBasis: conv(lot.costBasis, from, targetCurrency, rate),
      totalCost: conv(lot.totalCost, from, targetCurrency, rate),
      currentPrice: conv(lot.currentPrice, from, targetCurrency, rate),
      holdingValue: conv(lot.holdingValue, from, targetCurrency, rate),
      unrealizedPL: conv(lot.unrealizedPL, from, targetCurrency, rate),
      currency: targetCurrency,
    })),
    employeeContribution: convOpt(p.employeeContribution, from, targetCurrency, rate),
    employeeEarnings: convOpt(p.employeeEarnings, from, targetCurrency, rate),
    employerMatching: convOpt(p.employerMatching, from, targetCurrency, rate),
    employerEarnings: convOpt(p.employerEarnings, from, targetCurrency, rate),
  }));

  const closedPositions: ClosedPortfolioPosition[] = res.closedPositions.map((c) => ({
    ...c,
    totalCost: conv(c.totalCost, from, targetCurrency, rate),
    totalProceeds: conv(c.totalProceeds, from, targetCurrency, rate),
    realizedPL: conv(c.realizedPL, from, targetCurrency, rate),
    averageBuyPrice: conv(c.averageBuyPrice, from, targetCurrency, rate),
    averageSellPrice: conv(c.averageSellPrice, from, targetCurrency, rate),
    currency: targetCurrency,
    lots: c.lots.map((lot) => ({
      ...lot,
      costBasis: conv(lot.costBasis, from, targetCurrency, rate),
      sellPrice: conv(lot.sellPrice, from, targetCurrency, rate),
      totalCost: conv(lot.totalCost, from, targetCurrency, rate),
      totalProceeds: conv(lot.totalProceeds, from, targetCurrency, rate),
      realizedPL: conv(lot.realizedPL, from, targetCurrency, rate),
      currency: targetCurrency,
    })),
  }));

  return {
    ...res,
    currency: targetCurrency,
    summary: convertSummary(res.summary, from, targetCurrency, rate),
    openPositions,
    closedPositions,
  };
}

function convertByAssetTypeMap(
  map: { [assetType: string]: number },
  from: string,
  to: AppCurrency,
  rate: number,
): { [assetType: string]: number } {
  const out: { [assetType: string]: number } = {};
  for (const [k, v] of Object.entries(map)) {
    out[k] = conv(v, from, to, rate);
  }
  return out;
}

function convertMonthlySummary(
  m: MonthlyDividendSummary,
  from: string,
  to: AppCurrency,
  rate: number,
): MonthlyDividendSummary {
  return {
    ...m,
    grossAmount: conv(m.grossAmount, from, to, rate),
    netAmount: conv(m.netAmount, from, to, rate),
    withholdingTax: conv(m.withholdingTax, from, to, rate),
    byAssetType: convertByAssetTypeMap(m.byAssetType, from, to, rate),
  };
}

export function convertDividendResponseCurrency(
  res: PortfolioDividendResponse,
  targetCurrency: AppCurrency,
  fallbackRate = 0,
): PortfolioDividendResponse {
  if (res.currency === targetCurrency) return res;
  const rate = resolveRate(res.exchangeRate, fallbackRate);
  if (rate <= 0) return res;
  const from = res.currency;

  const monthlyDividends = res.monthlyDividends.map((m) =>
    convertMonthlySummary(m, from, targetCurrency, rate),
  );

  const annualDividends = res.annualDividends.map((a) => ({
    ...a,
    grossAmount: conv(a.grossAmount, from, targetCurrency, rate),
    netAmount: conv(a.netAmount, from, targetCurrency, rate),
    withholdingTax: conv(a.withholdingTax, from, targetCurrency, rate),
    byAssetType: convertByAssetTypeMap(a.byAssetType, from, targetCurrency, rate),
    monthlyBreakdown: a.monthlyBreakdown.map((m) =>
      convertMonthlySummary(m, from, targetCurrency, rate),
    ),
  }));

  const assetTypeSummaries: AssetTypeDividendSummary[] = res.assetTypeSummaries.map((a) => ({
    ...a,
    totalGrossDividends: conv(a.totalGrossDividends, from, targetCurrency, rate),
    totalNetDividends: conv(a.totalNetDividends, from, targetCurrency, rate),
    totalWithholdingTax: conv(a.totalWithholdingTax, from, targetCurrency, rate),
    totalCostBasis: convOpt(a.totalCostBasis, from, targetCurrency, rate),
    currentValue: convOpt(a.currentValue, from, targetCurrency, rate),
    projectedAnnualDividends: convOpt(a.projectedAnnualDividends, from, targetCurrency, rate),
  }));

  const symbolSummaries: SymbolDividendSummary[] = res.symbolSummaries.map((s) => ({
    ...s,
    convertedNetDividends: conv(s.convertedNetDividends, from, targetCurrency, rate),
    convertedGrossDividends: conv(s.convertedGrossDividends, from, targetCurrency, rate),
    convertedWithholdingTax: conv(s.convertedWithholdingTax, from, targetCurrency, rate),
    currentCostBasis: conv(s.currentCostBasis, from, targetCurrency, rate),
    currentValue: conv(s.currentValue, from, targetCurrency, rate),
    projectedAnnualIncome: conv(s.projectedAnnualIncome, from, targetCurrency, rate),
  }));

  const records: DividendRecord[] = res.records.map((r) => ({
    ...r,
    convertedNetAmount: conv(r.convertedNetAmount, from, targetCurrency, rate),
    convertedGrossAmount: conv(r.convertedGrossAmount, from, targetCurrency, rate),
    convertedWithholdingTax: conv(r.convertedWithholdingTax, from, targetCurrency, rate),
  }));

  return {
    ...res,
    currency: targetCurrency,
    totalGrossDividends: conv(res.totalGrossDividends, from, targetCurrency, rate),
    totalNetDividends: conv(res.totalNetDividends, from, targetCurrency, rate),
    totalWithholdingTax: conv(res.totalWithholdingTax, from, targetCurrency, rate),
    projectedAnnualDividends: conv(res.projectedAnnualDividends, from, targetCurrency, rate),
    annualDividends,
    monthlyDividends,
    assetTypeSummaries,
    symbolSummaries,
    records,
  };
}

export function convertAllocationResponseCurrency(
  res: PortfolioAllocationResponse,
  targetCurrency: AppCurrency,
  fallbackRate = 0,
): PortfolioAllocationResponse {
  if (res.currency === targetCurrency) return res;
  const rate = resolveRate(res.exchangeRate, fallbackRate);
  if (rate <= 0) return res;
  const from = res.currency;

  return {
    ...res,
    currency: targetCurrency,
    totalPortfolioValue: conv(res.totalPortfolioValue, from, targetCurrency, rate),
    recommendations: res.recommendations.map((r) => ({
      ...r,
      currentValue: conv(r.currentValue, from, targetCurrency, rate),
      rebalanceAmount: conv(r.rebalanceAmount, from, targetCurrency, rate),
    })),
    holdingsConcentration: res.holdingsConcentration.map((h) => ({
      ...h,
      value: conv(h.value, from, targetCurrency, rate),
    })),
  };
}

function convertSymbolPerf(
  s: SymbolPerformance,
  from: string,
  to: AppCurrency,
  rate: number,
): SymbolPerformance {
  return {
    ...s,
    investedCost: conv(s.investedCost, from, to, rate),
    currentValue: conv(s.currentValue, from, to, rate),
    unrealizedPL: conv(s.unrealizedPL, from, to, rate),
    realizedPL: conv(s.realizedPL, from, to, rate),
    totalReturnAmount: conv(s.totalReturnAmount, from, to, rate),
    totalReturn: conv(s.totalReturn, from, to, rate),
  };
}

export function convertPerformanceResponseCurrency(
  res: PortfolioPerformanceResponse,
  targetCurrency: AppCurrency,
  fallbackRate = 0,
): PortfolioPerformanceResponse {
  if (res.currency === targetCurrency) return res;
  const rate = resolveRate(res.exchangeRate, fallbackRate);
  if (rate <= 0) return res;
  const from = res.currency;

  const assetTypePerformance: AssetClassPerformance[] = res.assetTypePerformance.map((a) => ({
    ...a,
    investedCost: conv(a.investedCost, from, targetCurrency, rate),
    currentValue: conv(a.currentValue, from, targetCurrency, rate),
    unrealizedPL: conv(a.unrealizedPL, from, targetCurrency, rate),
    realizedPL: conv(a.realizedPL, from, targetCurrency, rate),
    totalReturn: conv(a.totalReturn, from, targetCurrency, rate),
  }));

  return {
    ...res,
    currency: targetCurrency,
    summary: convertSummary(res.summary, from, targetCurrency, rate),
    assetTypePerformance,
    topGainers: res.topGainers.map((s) => convertSymbolPerf(s, from, targetCurrency, rate)),
    topLosers: res.topLosers.map((s) => convertSymbolPerf(s, from, targetCurrency, rate)),
    symbolPerformance: res.symbolPerformance.map((s) =>
      convertSymbolPerf(s, from, targetCurrency, rate),
    ),
  };
}
