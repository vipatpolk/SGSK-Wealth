import {
  type AnnualDividendSummary,
  type AppLang,
  type AssetTypeDividendSummary,
  type DividendRecord,
  type LocalTransaction,
  type MonthlyDividendSummary,
  type PortfolioDividendResponse,
  type PortfolioHoldingsResponse,
  type PriceData,
  type SymbolDividendSummary,
} from '@sgsk-wealth/contracts';
import {
  convertCurrency,
  displaySymbol,
  getAssetType,
  getAssetTypeLabel,
  getSymbolName,
} from '../format.utils';
import { classifyTx, DEFAULT_FX_RATE, WHT_RATES } from './fifo-engine';
import { buildLocalHoldingsResponse } from './holdings';

export function buildLocalDividendResponse(
  transactions: LocalTransaction[],
  currency: 'USD' | 'THB' = 'THB',
  pricesMap: Map<string, PriceData> = new Map(),
  exchangeRate: number = DEFAULT_FX_RATE,
  lang: AppLang = 'en',
  precomputedHoldings?: PortfolioHoldingsResponse
): PortfolioDividendResponse {
  const rate = exchangeRate > 0 ? exchangeRate : DEFAULT_FX_RATE;
  const holdings =
    precomputedHoldings ?? buildLocalHoldingsResponse(transactions, 'all', currency, pricesMap, rate, lang);

  const divTxs = transactions
    .filter((tx) => classifyTx(tx).type === 'DIVIDEND')
    .sort((a, b) => b.date.localeCompare(a.date));

  const records: DividendRecord[] = [];
  let totalGrossDividends = 0;
  let totalNetDividends = 0;
  let totalWithholdingTax = 0;

  const annualMap = new Map<number, AnnualDividendSummary>();
  const monthlyMap = new Map<string, MonthlyDividendSummary>();
  const assetTypeMap = new Map<string, AssetTypeDividendSummary>();
  const symbolMap = new Map<string, SymbolDividendSummary>();
  const assetTypeSymbols = new Map<string, Set<string>>();

  for (const tx of divTxs) {
    const symbol = tx.symbol.trim().toUpperCase();
    const assetType = getAssetType(tx.assetType, symbol);
    const whtRate = WHT_RATES[assetType] ?? 0.15;
    const shares = Math.abs(tx.quantity);
    const dps = tx.price;
    const grossNative = shares * dps;
    const whtNative = grossNative * whtRate;
    const netNative = grossNative - whtNative;

    const gross = convertCurrency(grossNative, tx.currency, currency, rate);
    const wht = convertCurrency(whtNative, tx.currency, currency, rate);
    const net = convertCurrency(netNative, tx.currency, currency, rate);

    totalGrossDividends += gross;
    totalWithholdingTax += wht;
    totalNetDividends += net;

    records.push({
      id: tx.id,
      symbol,
      displaySymbol: displaySymbol(symbol),
      date: tx.date,
      assetType,
      assetTypeLabel: getAssetTypeLabel(assetType, symbol, lang),
      shares,
      dividendPerShare: dps,
      grossAmount: grossNative,
      withholdingTax: whtNative,
      withholdingTaxRate: whtRate * 100,
      netAmount: netNative,
      currency: tx.currency,
      convertedNetAmount: net,
      convertedGrossAmount: gross,
      convertedWithholdingTax: wht,
    });

    const year = Number(tx.date.slice(0, 4)) || new Date().getFullYear();
    const month = Number(tx.date.slice(5, 7)) || 1;
    const yearMonth = `${year}-${String(month).padStart(2, '0')}`;

    const monthEntry = monthlyMap.get(yearMonth) || {
      yearMonth,
      year,
      month,
      grossAmount: 0,
      netAmount: 0,
      withholdingTax: 0,
      byAssetType: {},
      recordCount: 0,
    };
    monthEntry.grossAmount += gross;
    monthEntry.netAmount += net;
    monthEntry.withholdingTax += wht;
    monthEntry.byAssetType[assetType] = (monthEntry.byAssetType[assetType] || 0) + net;
    monthEntry.recordCount += 1;
    monthlyMap.set(yearMonth, monthEntry);

    const yearEntry = annualMap.get(year) || {
      year,
      grossAmount: 0,
      netAmount: 0,
      withholdingTax: 0,
      byAssetType: {},
      recordCount: 0,
      monthlyBreakdown: [],
    };
    yearEntry.grossAmount += gross;
    yearEntry.netAmount += net;
    yearEntry.withholdingTax += wht;
    yearEntry.byAssetType[assetType] = (yearEntry.byAssetType[assetType] || 0) + net;
    yearEntry.recordCount += 1;
    annualMap.set(year, yearEntry);

    const symSet = assetTypeSymbols.get(assetType) || new Set<string>();
    symSet.add(symbol);
    assetTypeSymbols.set(assetType, symSet);

    const atEntry = assetTypeMap.get(assetType) || {
      assetType,
      assetTypeLabel: getAssetTypeLabel(assetType, undefined, lang),
      totalGrossDividends: 0,
      totalNetDividends: 0,
      totalWithholdingTax: 0,
      percentageOfTotal: 0,
      symbolCount: 0,
      recordCount: 0,
      totalCostBasis: 0,
      currentValue: 0,
      projectedAnnualDividends: 0,
      yieldOnCostPercent: 0,
      currentYieldPercent: 0,
    };
    atEntry.totalGrossDividends += gross;
    atEntry.totalNetDividends += net;
    atEntry.totalWithholdingTax += wht;
    atEntry.recordCount += 1;
    atEntry.symbolCount = symSet.size;
    assetTypeMap.set(assetType, atEntry);

    const pos = holdings.openPositions.find((p) => p.symbol === symbol);
    const pd = pricesMap.get(symbol);
    const symEntry = symbolMap.get(symbol) || {
      symbol,
      displaySymbol: displaySymbol(symbol),
      name:
        pos?.name ||
        getSymbolName(symbol, pd?.name || '', lang, pd?.nameTh || '', assetType) ||
        displaySymbol(symbol),
      nameTh: pos?.nameTh || pd?.nameTh || '',
      assetType,
      assetTypeLabel: getAssetTypeLabel(assetType, symbol, lang),
      currency: tx.currency,
      totalGrossDividends: 0,
      totalNetDividends: 0,
      totalWithholdingTax: 0,
      convertedNetDividends: 0,
      convertedGrossDividends: 0,
      convertedWithholdingTax: 0,
      dividendCount: 0,
      firstDividendDate: tx.date,
      lastDividendDate: tx.date,
      currentShares: pos?.totalShares ?? 0,
      currentCostBasis: pos?.totalCost ?? 0,
      currentValue: pos?.holdingValue ?? 0,
      trailingAnnualDPS: 0,
      currentYieldPercent: 0,
      yieldOnCostPercent: 0,
      projectedAnnualIncome: 0,
      recentDistributions: [],
    };
    symEntry.totalGrossDividends += grossNative;
    symEntry.totalNetDividends += netNative;
    symEntry.totalWithholdingTax += whtNative;
    symEntry.convertedNetDividends += net;
    symEntry.convertedGrossDividends += gross;
    symEntry.convertedWithholdingTax += wht;
    symEntry.dividendCount += 1;
    if (tx.date < symEntry.firstDividendDate) symEntry.firstDividendDate = tx.date;
    if (tx.date > symEntry.lastDividendDate) symEntry.lastDividendDate = tx.date;
    symbolMap.set(symbol, symEntry);
  }

  for (const symEntry of symbolMap.values()) {
    symEntry.yieldOnCostPercent =
      symEntry.currentCostBasis > 0
        ? (symEntry.convertedNetDividends / symEntry.currentCostBasis) * 100
        : 0;
    symEntry.currentYieldPercent =
      symEntry.currentValue > 0 ? (symEntry.convertedNetDividends / symEntry.currentValue) * 100 : 0;
    symEntry.projectedAnnualIncome = symEntry.convertedNetDividends;
  }

  for (const atEntry of assetTypeMap.values()) {
    atEntry.percentageOfTotal =
      totalNetDividends > 0 ? (atEntry.totalNetDividends / totalNetDividends) * 100 : 0;
  }

  const monthlyDividends = [...monthlyMap.values()].sort((a, b) =>
    a.yearMonth.localeCompare(b.yearMonth)
  );
  const annualDividends = [...annualMap.values()]
    .map((a) => ({
      ...a,
      monthlyBreakdown: monthlyDividends.filter((m) => m.year === a.year),
    }))
    .sort((a, b) => b.year - a.year);

  const openCost = holdings.summary.openInvested;
  const openValue = holdings.summary.totalValue;

  return {
    currency,
    exchangeRate: rate,
    totalGrossDividends,
    totalNetDividends,
    totalWithholdingTax,
    effectiveTaxRate:
      totalGrossDividends > 0 ? (totalWithholdingTax / totalGrossDividends) * 100 : 0,
    projectedAnnualDividends: totalNetDividends,
    portfolioDividendYield: openValue > 0 ? (totalNetDividends / openValue) * 100 : 0,
    portfolioYieldOnCost: openCost > 0 ? (totalNetDividends / openCost) * 100 : 0,
    annualDividends,
    monthlyDividends,
    assetTypeSummaries: [...assetTypeMap.values()].sort(
      (a, b) => b.totalNetDividends - a.totalNetDividends
    ),
    symbolSummaries: [...symbolMap.values()].sort(
      (a, b) => b.convertedNetDividends - a.convertedNetDividends
    ),
    records,
    error: null,
  };
}
