import type { PortfolioDividendResponse, PortfolioSummary, SymbolPerformance } from '@sgsk-wealth/contracts';

export interface TotalReturnWithDividendResult {
  netDividends: number;
  totalReturnWithDividend: number;
  totalReturnWithDividendPercent: number;
}

/**
 * Calculates total portfolio return including net dividends received,
 * optionally bounded to a `[startDate, endDate]` YYYY-MM-DD window.
 */
export function calculateTotalReturnWithDividend(
  summary?: PortfolioSummary | null,
  dividends?: PortfolioDividendResponse | null,
  startDate = '',
  endDate = '',
): TotalReturnWithDividendResult {
  const baseReturn = summary?.totalReturn ?? 0;
  const totalInvested = summary?.totalInvested ?? 0;

  let netDividends = 0;
  if (dividends) {
    const start = startDate.trim();
    const end = endDate.trim();
    if (!start && !end) {
      netDividends = dividends.totalNetDividends ?? 0;
    } else if (Array.isArray(dividends.records) && dividends.records.length > 0) {
      netDividends = dividends.records.reduce((sum, rec) => {
        const d = (rec.date || '').slice(0, 10);
        if (start && d < start) return sum;
        if (end && d > end) return sum;
        return sum + (rec.convertedNetAmount ?? 0);
      }, 0);
    }
  }

  const totalReturnWithDividend = baseReturn + netDividends;
  const totalReturnWithDividendPercent =
    totalInvested > 0 ? (totalReturnWithDividend / totalInvested) * 100 : 0;

  return {
    netDividends,
    totalReturnWithDividend,
    totalReturnWithDividendPercent,
  };
}

/**
 * Aggregates converted net dividends per normalized symbol key, optionally bounded
 * to an inclusive `[startDate, endDate]` YYYY-MM-DD window.
 */
export function buildSymbolNetDividendsMap(
  dividends?: PortfolioDividendResponse | null,
  startDate = '',
  endDate = '',
): Map<string, number> {
  const map = new Map<string, number>();
  if (!dividends) return map;

  const start = startDate.trim();
  const end = endDate.trim();

  if (!start && !end && Array.isArray(dividends.symbolSummaries) && dividends.symbolSummaries.length > 0) {
    for (const s of dividends.symbolSummaries) {
      const key = (s.symbol || '').trim().toUpperCase();
      if (!key) continue;
      map.set(key, (map.get(key) ?? 0) + (s.convertedNetDividends ?? 0));
    }
    return map;
  }

  if (Array.isArray(dividends.records)) {
    for (const rec of dividends.records) {
      const d = (rec.date || '').slice(0, 10);
      if (start && d < start) continue;
      if (end && d > end) continue;
      const key = (rec.symbol || '').trim().toUpperCase();
      if (!key) continue;
      map.set(key, (map.get(key) ?? 0) + (rec.convertedNetAmount ?? 0));
    }
  }

  return map;
}

/**
 * Calculates a symbol's total return including net dividends received.
 */
export function calculateSymbolReturnWithDividend(
  row: Pick<SymbolPerformance, 'symbol' | 'investedCost' | 'totalReturn' | 'totalReturnAmount'>,
  netDividendsBySymbol: ReadonlyMap<string, number>,
): TotalReturnWithDividendResult {
  const baseReturn = row.totalReturn ?? row.totalReturnAmount ?? 0;
  const investedCost = row.investedCost ?? 0;
  const netDividends = netDividendsBySymbol.get((row.symbol || '').trim().toUpperCase()) ?? 0;
  const totalReturnWithDividend = baseReturn + netDividends;
  const totalReturnWithDividendPercent =
    investedCost > 0 ? (totalReturnWithDividend / investedCost) * 100 : 0;

  return {
    netDividends,
    totalReturnWithDividend,
    totalReturnWithDividendPercent,
  };
}
