import type { PortfolioDividendResponse, PortfolioSummary } from '@sgsk-wealth/contracts';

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
