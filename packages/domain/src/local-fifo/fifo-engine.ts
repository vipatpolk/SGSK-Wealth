import {
  type ClosedShareLot,
  type LocalTransaction,
  type ShareLot,
  type SymbolTransaction,
  type SymbolTransactionSummary,
} from '@sgsk-wealth/contracts';
import { getAssetType, normalizeAssetType } from '../format.utils';

export const EPSILON = 1e-7;
export const DEFAULT_FX_RATE = 34.5;

export const WHT_RATES: Record<string, number> = {
  'thai-stock': 0.1,
  'mutual-fund': 0.1,
  'us-stock': 0.15,
  bond: 0.15,
};

export const SAMPLE_LOCAL_TRANSACTIONS: Omit<LocalTransaction, 'id' | 'createdAt' | 'updatedAt'>[] = [
  {
    symbol: 'AAPL',
    date: '2025-01-15',
    quantity: 10,
    price: 185,
    currency: 'USD',
    assetType: 'us-stock',
    txType: 'BUY',
    fee: 2.5,
    note: 'Core US tech allocation',
  },
  {
    symbol: 'NVDA',
    date: '2025-03-10',
    quantity: 8,
    price: 118,
    currency: 'USD',
    assetType: 'us-stock',
    txType: 'BUY',
    fee: 2.0,
  },
  {
    symbol: 'PTT.BK',
    date: '2025-02-05',
    quantity: 500,
    price: 32.5,
    currency: 'THB',
    assetType: 'thai-stock',
    txType: 'BUY',
    fee: 26,
  },
  {
    symbol: 'BTC.CRYPTO',
    date: '2025-04-01',
    quantity: 0.025,
    price: 2950000,
    currency: 'THB',
    assetType: 'crypto',
    txType: 'BUY',
    fee: 185,
  },
  {
    symbol: 'MSFT',
    date: '2024-09-01',
    quantity: 5,
    price: 410,
    currency: 'USD',
    assetType: 'us-stock',
    txType: 'BUY',
    fee: 2,
  },
  {
    symbol: 'MSFT',
    date: '2025-02-20',
    quantity: -5,
    price: 448,
    currency: 'USD',
    assetType: 'us-stock',
    txType: 'SELL',
    fee: 2,
  },
  {
    symbol: 'PTT.BK',
    date: '2025-04-25',
    quantity: 500,
    price: 1.3,
    currency: 'THB',
    assetType: 'thai-stock',
    txType: 'DIVIDEND',
  },
  {
    symbol: 'AAPL',
    date: '2025-05-15',
    quantity: 10,
    price: 0.26,
    currency: 'USD',
    assetType: 'us-stock',
    txType: 'DIVIDEND',
  },
];

function parseCsvRows(csvText: string): string[][] {
  const cleanText = csvText.replace(/^\uFEFF/, '');
  const rows: string[][] = [];
  let row: string[] = [];
  let field = '';
  let inQuotes = false;

  for (let i = 0; i < cleanText.length; i++) {
    const ch = cleanText[i];
    if (inQuotes) {
      if (ch === '"') {
        if (cleanText[i + 1] === '"') {
          field += '"';
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        field += ch;
      }
      continue;
    }

    if (ch === '"') {
      inQuotes = true;
    } else if (ch === ',') {
      row.push(field.trim());
      field = '';
    } else if (ch === '\r') {
      if (cleanText[i + 1] === '\n') i++;
      row.push(field.trim());
      if (row.some((cell) => cell.length > 0)) rows.push(row);
      row = [];
      field = '';
    } else if (ch === '\n') {
      row.push(field.trim());
      if (row.some((cell) => cell.length > 0)) rows.push(row);
      row = [];
      field = '';
    } else {
      field += ch;
    }
  }

  if (field.length > 0 || row.length > 0) {
    row.push(field.trim());
    if (row.some((cell) => cell.length > 0)) rows.push(row);
  }
  return rows;
}

export function parseLocalTransactionsCsv(
  csvText: string,
  defaultAssetType = 'us-stock'
): Omit<LocalTransaction, 'id' | 'createdAt' | 'updatedAt'>[] {
  const rows = parseCsvRows(csvText);
  if (rows.length < 2) return [];

  const header = rows[0].map((h) => h.trim().toLowerCase());
  const findIdx = (...names: string[]): number => {
    const exact = header.findIndex((h) => names.some((n) => h === n));
    if (exact !== -1) return exact;
    return header.findIndex((h) => names.some((n) => h.includes(n)));
  };

  const symIdx = Math.max(0, findIdx('symbol', 'ticker'));
  const dateIdx = Math.max(1, findIdx('date'));
  const qtyIdx = Math.max(2, findIdx('quantity', 'qty', 'shares', 'units'));
  const priceIdx = Math.max(3, findIdx('price'));
  const currIdx = Math.max(4, findIdx('currency', 'curr'));
  const feeIdx = findIdx('fee', 'commission', 'comm', 'brokerage');
  const assetIdx = findIdx('assettype', 'asset type', 'asset');
  const txTypeIdx = findIdx('transaction type', 'tx_type', 'txtype', 'action', 'type');
  const exFromIdx = findIdx('exchange from', 'exchange_from', 'switch from', 'from');
  const exToIdx = findIdx('exchange to', 'exchange_to', 'switch to', 'to');
  const noteIdx = findIdx('note', 'memo', 'remark');

  const out: Omit<LocalTransaction, 'id' | 'createdAt' | 'updatedAt'>[] = [];
  for (let i = 1; i < rows.length; i++) {
    const cols = rows[i];
    if (cols.length < 5) continue;

    const symbol = (cols[symIdx] || '').trim().toUpperCase();
    const date = (cols[dateIdx] || '').trim();
    const quantity = Number((cols[qtyIdx] || '').replace(/,/g, ''));
    const price = Number((cols[priceIdx] || '').replace(/,/g, ''));

    if (
      !symbol ||
      !date ||
      !Number.isFinite(quantity) ||
      !Number.isFinite(price) ||
      quantity === 0
    ) {
      continue;
    }

    const currencyRaw = (cols[currIdx] || 'USD').trim().toUpperCase();
    const currency = currencyRaw === 'THB' ? 'THB' : 'USD';
    const feeVal =
      feeIdx !== -1 && cols[feeIdx] ? Number(cols[feeIdx].replace(/,/g, '')) : undefined;
    const rawAsset = assetIdx !== -1 ? cols[assetIdx] : '';
    const parsedAsset = rawAsset ? normalizeAssetType(rawAsset) : null;
    const assetType = parsedAsset || getAssetType(defaultAssetType, symbol);
    const rawTxType =
      txTypeIdx !== -1 && cols[txTypeIdx] ? cols[txTypeIdx].trim().toUpperCase() : undefined;
    const exchangeFrom = exFromIdx !== -1 && cols[exFromIdx] ? cols[exFromIdx].trim() : undefined;
    const exchangeTo = exToIdx !== -1 && cols[exToIdx] ? cols[exToIdx].trim() : undefined;
    const note = noteIdx !== -1 && cols[noteIdx] ? cols[noteIdx].trim() : undefined;

    out.push({
      symbol,
      date,
      quantity,
      price,
      currency,
      assetType,
      txType: rawTxType || (quantity < 0 ? 'SELL' : 'BUY'),
      fee: feeVal !== undefined && !Number.isNaN(feeVal) ? feeVal : undefined,
      exchangeFrom,
      exchangeTo,
      note,
    });
  }

  return out;
}

function parseCalendarDate(year: number, month: number, day: number): string | null {
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  const d = new Date(Date.UTC(year, month - 1, day));
  if (
    d.getUTCFullYear() !== year ||
    d.getUTCMonth() !== month - 1 ||
    d.getUTCDate() !== day
  ) {
    return null;
  }
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
}

export function parseSortDate(dateStr: string): string {
  const s = (dateStr || '').trim();
  if (!s) return '';

  const ymd = /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$/.exec(s);
  if (ymd) {
    const parsed = parseCalendarDate(Number(ymd[1]), Number(ymd[2]), Number(ymd[3]));
    if (parsed) return parsed;
  }

  const dmySlash = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(s);
  if (dmySlash) {
    const parsedDmy = parseCalendarDate(Number(dmySlash[3]), Number(dmySlash[2]), Number(dmySlash[1]));
    if (parsedDmy) return parsedDmy;
    const parsedMdy = parseCalendarDate(Number(dmySlash[3]), Number(dmySlash[1]), Number(dmySlash[2]));
    if (parsedMdy) return parsedMdy;
  }

  const dmyDot = /^(\d{1,2})\.(\d{1,2})\.(\d{4})$/.exec(s);
  if (dmyDot) {
    const parsed = parseCalendarDate(Number(dmyDot[3]), Number(dmyDot[2]), Number(dmyDot[1]));
    if (parsed) return parsed;
  }

  return s;
}

function isInflowTx(tx: LocalTransaction): boolean {
  const tt = (tx.txType || '').toUpperCase();
  if (tt.includes('DIVIDEND') || tt === 'DIV') return false;
  if (
    tx.exchangeTo ||
    tt.includes('SELL') ||
    tt.includes('OUT') ||
    tt.includes('EX-OUT') ||
    tt.includes('SW-OUT')
  ) {
    return false;
  }
  if (
    tx.exchangeFrom ||
    tt.includes('BUY') ||
    tt.includes('IN') ||
    tt.includes('EX-IN') ||
    tt.includes('SW-IN')
  ) {
    return true;
  }
  return tx.quantity >= 0;
}

export function classifyTx(
  tx: LocalTransaction
): { type: SymbolTransaction['type']; isExchange: boolean } {
  const tt = (tx.txType || '').toUpperCase();
  if (tt.includes('DIVIDEND') || tt === 'DIV' || tt.includes('INCOME') || tt.includes('DISTRIBUTION')) {
    return { type: 'DIVIDEND', isExchange: false };
  }
  if (
    tx.exchangeTo ||
    ['EXCHANGE_OUT', 'EXCHANGE OUT', 'EXCHNAGE OUT', 'SWITCH_OUT', 'SWITCH OUT', 'EX-OUT', 'SW-OUT'].some((kw) =>
      tt.includes(kw)
    )
  ) {
    return { type: 'EXCHANGE_OUT', isExchange: true };
  }
  if (
    tx.exchangeFrom ||
    ['EXCHANGE_IN', 'EXCHANGE IN', 'EXCHNAGE IN', 'SWITCH_IN', 'SWITCH IN', 'EX-IN', 'SW-IN'].some((kw) =>
      tt.includes(kw)
    )
  ) {
    return { type: 'EXCHANGE_IN', isExchange: true };
  }
  if (tt.includes('SELL') || tx.quantity < 0) {
    return { type: 'SELL', isExchange: false };
  }
  return { type: 'BUY', isExchange: false };
}

export interface InternalOpenSummary {
  symbol: string;
  assetType: string;
  currency: string;
  totalShares: number;
  totalCost: number;
  averageCost: number;
  lots: ShareLot[];
  employeeShares?: number;
  employerShares?: number;
  employeeContribution?: number;
  employeeEarnings?: number;
  employerMatching?: number;
  employerEarnings?: number;
  pvdFundName?: string;
  pvdAmcName?: string;
}

export interface InternalClosedSummary {
  symbol: string;
  assetType: string;
  currency: string;
  closedShares: number;
  totalCost: number;
  totalProceeds: number;
  realizedPL: number;
  realizedPLPercent: number;
  averageBuyPrice: number;
  averageSellPrice: number;
  lots: ClosedShareLot[];
}

export interface LocalFifoResult {
  openSummaries: InternalOpenSummary[];
  closedSummaries: InternalClosedSummary[];
  transactionSummaries: SymbolTransactionSummary[];
}

export function processLocalTransactionsFifo(transactions: LocalTransaction[]): LocalFifoResult {
  const bySymbol = new Map<string, LocalTransaction[]>();
  for (const tx of transactions) {
    const cleanSymbol = tx.symbol.trim().toUpperCase();
    const normalizedAsset = getAssetType(tx.assetType, cleanSymbol);
    let key = cleanSymbol;
    if (normalizedAsset === 'provident-fund') {
      const scope = (tx.pvdFundName || tx.pvdAmcName || '').trim().toLowerCase();
      if (scope) {
        key = `${cleanSymbol}::${scope}`;
      }
    }
    const list = bySymbol.get(key) || [];
    list.push({ ...tx, symbol: cleanSymbol });
    bySymbol.set(key, list);
  }

  const openSummaries: InternalOpenSummary[] = [];
  const closedSummaries: InternalClosedSummary[] = [];
  const transactionSummaries: SymbolTransactionSummary[] = [];

  for (const list of bySymbol.values()) {
    const symbol = list[0].symbol;
    const sorted = [...list].sort((a, b) => {
      const dateCmp = parseSortDate(a.date).localeCompare(parseSortDate(b.date));
      if (dateCmp !== 0) return dateCmp;
      return (isInflowTx(a) ? 0 : 1) - (isInflowTx(b) ? 0 : 1);
    });

    const currency = sorted[0].currency || 'USD';
    const assetType = getAssetType(sorted[0].assetType, symbol);

    const openLots: ShareLot[] = [];
    const closedLots: ClosedShareLot[] = [];
    const processedTx: SymbolTransaction[] = [];

    let runningShares = 0;
    let runningTotalCost = 0;
    let totalBuyShares = 0;
    let totalSellShares = 0;
    let totalBuyAmount = 0;
    let totalSellAmount = 0;
    let buyCount = 0;
    let sellCount = 0;
    let exchangeCount = 0;
    let totalRealizedPL = 0;
    let totalRealizedCostBasis = 0;

    sorted.forEach((tx, idx) => {
      const qty = Math.abs(tx.quantity);
      const price = tx.price;
      const fee = tx.fee ?? 0;
      const txId = tx.id || `${symbol}-${tx.date}-${idx + 1}`;
      const { type: txType, isExchange } = classifyTx(tx);
      if (isExchange) exchangeCount++;

      if (txType === 'DIVIDEND') {
        const runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0;
        processedTx.push({
          id: txId,
          symbol,
          date: tx.date,
          type: 'DIVIDEND',
          quantity: qty,
          rawQuantity: tx.quantity,
          price,
          totalAmount: qty * price,
          currency: tx.currency,
          assetType: tx.assetType,
          runningShares,
          runningTotalCost,
          runningAverageCost: runningAvg,
          exchangeFrom: tx.exchangeFrom,
          exchangeTo: tx.exchangeTo,
        });
        return;
      }

      if (txType === 'BUY' || txType === 'EXCHANGE_IN') {
        if (!isExchange) buyCount++;
        const totalAmount = qty * price + fee;
        const lotCostBasis = qty > 0 ? totalAmount / qty : price;
        totalBuyShares += qty;
        totalBuyAmount += totalAmount;
        runningShares += qty;
        runningTotalCost += totalAmount;
        const runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0;

        openLots.push({
          symbol,
          purchaseDate: tx.date,
          quantity: qty,
          costBasis: lotCostBasis,
          totalCost: totalAmount,
          assetType,
          note: tx.note,
        });

        processedTx.push({
          id: txId,
          symbol,
          date: tx.date,
          type: txType,
          quantity: qty,
          rawQuantity: tx.quantity,
          price,
          totalAmount,
          currency: tx.currency,
          assetType,
          runningShares,
          runningTotalCost,
          runningAverageCost: runningAvg,
          exchangeFrom: tx.exchangeFrom,
          exchangeTo: tx.exchangeTo,
        });
      } else {
        if (!isExchange) sellCount++;
        const grossProceeds = qty * price;
        const netProceeds = Math.max(0, grossProceeds - fee);
        const effectiveSellPrice = qty > 0 ? netProceeds / qty : price;
        totalSellShares += qty;
        totalSellAmount += netProceeds;

        let remainingToSell = qty;
        let matchedCost = 0;
        let matchedProceeds = 0;
        let matchedQtyTotal = 0;

        for (const lot of openLots) {
          if (remainingToSell <= EPSILON) break;
          if (lot.quantity <= EPSILON) continue;

          const matchedQty = Math.min(lot.quantity, remainingToSell);
          const buyCost = matchedQty * lot.costBasis;
          const sellProceeds = matchedQty * effectiveSellPrice;
          const lotRealizedPL = sellProceeds - buyCost;
          const lotRealizedPLPct = buyCost > 0 ? (lotRealizedPL / buyCost) * 100 : 0;

          closedLots.push({
            symbol,
            purchaseDate: lot.purchaseDate,
            closeDate: tx.date,
            quantity: matchedQty,
            costBasis: lot.costBasis,
            sellPrice: effectiveSellPrice,
            totalCost: buyCost,
            totalProceeds: sellProceeds,
            realizedPL: lotRealizedPL,
            realizedPLPercent: lotRealizedPLPct,
            currency: tx.currency,
            assetType,
          });

          lot.quantity -= matchedQty;
          lot.totalCost = lot.quantity * lot.costBasis;
          remainingToSell -= matchedQty;
          matchedCost += buyCost;
          matchedProceeds += sellProceeds;
          matchedQtyTotal += matchedQty;
        }

        let txRealizedPL: number | undefined;
        let txRealizedPLPct: number | undefined;
        if (matchedQtyTotal > EPSILON) {
          txRealizedPL = matchedProceeds - matchedCost;
          txRealizedPLPct = matchedCost > 0 ? (txRealizedPL / matchedCost) * 100 : 0;
          totalRealizedPL += txRealizedPL;
          totalRealizedCostBasis += matchedCost;
        }

        runningShares = Math.max(0, runningShares - qty);
        runningTotalCost = Math.max(0, runningTotalCost - matchedCost);
        if (runningShares <= EPSILON) {
          runningShares = 0;
          runningTotalCost = 0;
        }
        const runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0;

        processedTx.push({
          id: txId,
          symbol,
          date: tx.date,
          type: txType,
          quantity: qty,
          rawQuantity: tx.quantity,
          price,
          totalAmount: netProceeds,
          currency: tx.currency,
          assetType,
          runningShares,
          runningTotalCost,
          runningAverageCost: runningAvg,
          realizedPL: txRealizedPL,
          realizedPLPercent: txRealizedPLPct,
          exchangeFrom: tx.exchangeFrom,
          exchangeTo: tx.exchangeTo,
        });
      }
    });

    const remainingLots = openLots.filter((lot) => lot.quantity > EPSILON);
    if (remainingLots.length > 0) {
      const totalShares = remainingLots.reduce((sum, lot) => sum + lot.quantity, 0);
      const totalCost = remainingLots.reduce((sum, lot) => sum + lot.totalCost, 0);
      const avgCost = totalShares > 0 ? totalCost / totalShares : 0;

      const empContrib = sorted.reduce((acc, t) => acc + (t.employeeContribution ?? 0), 0);
      const empEarnings = sorted.reduce((acc, t) => acc + (t.employeeEarnings ?? 0), 0);
      const emprMatch = sorted.reduce((acc, t) => acc + (t.employerMatching ?? 0), 0);
      const emprEarnings = sorted.reduce((acc, t) => acc + (t.employerEarnings ?? 0), 0);
      const pvdFundName = sorted.find((t) => t.pvdFundName)?.pvdFundName;
      const pvdAmcName = sorted.find((t) => t.pvdAmcName)?.pvdAmcName;

      openSummaries.push({
        symbol,
        assetType,
        currency,
        totalShares,
        totalCost,
        averageCost: avgCost,
        lots: remainingLots,
        employeeContribution: empContrib > 0 ? empContrib : undefined,
        employeeEarnings: empEarnings !== 0 ? empEarnings : undefined,
        employerMatching: emprMatch > 0 ? emprMatch : undefined,
        employerEarnings: emprEarnings !== 0 ? emprEarnings : undefined,
        pvdFundName,
        pvdAmcName,
      });
    }

    if (closedLots.length > 0) {
      const closedShares = closedLots.reduce((sum, lot) => sum + lot.quantity, 0);
      const totalCost = closedLots.reduce((sum, lot) => sum + lot.totalCost, 0);
      const totalProceeds = closedLots.reduce((sum, lot) => sum + lot.totalProceeds, 0);
      const realizedPL = totalProceeds - totalCost;
      const realizedPLPercent = totalCost > 0 ? (realizedPL / totalCost) * 100 : 0;

      closedSummaries.push({
        symbol,
        assetType,
        currency,
        closedShares,
        totalCost,
        totalProceeds,
        realizedPL,
        realizedPLPercent,
        averageBuyPrice: closedShares > 0 ? totalCost / closedShares : 0,
        averageSellPrice: closedShares > 0 ? totalProceeds / closedShares : 0,
        lots: closedLots,
      });
    }

    const avgBuy = totalBuyShares > 0 ? totalBuyAmount / totalBuyShares : 0;
    const avgSell = totalSellShares > 0 ? totalSellAmount / totalSellShares : 0;
    const overallRealizedPct =
      totalRealizedCostBasis > 0 ? (totalRealizedPL / totalRealizedCostBasis) * 100 : 0;

    if (assetType !== 'provident-fund') {
      transactionSummaries.push({
        symbol,
        assetType,
        currency,
        totalTransactions: sorted.length,
        buyCount,
        sellCount,
        exchangeCount,
        totalBuyShares,
        totalSellShares,
        totalBuyAmount,
        totalSellAmount,
        averageBuyPrice: avgBuy,
        averageSellPrice: avgSell,
        netShares: runningShares,
        netInvested: runningTotalCost,
        currentStatus: runningShares > EPSILON ? 'OPEN' : 'CLOSED',
        realizedPL: totalRealizedPL,
        realizedPLPercent: overallRealizedPct,
        firstTradeDate: sorted[0].date,
        lastTradeDate: sorted[sorted.length - 1].date,
        transactions: processedTx,
      });
    }
  }

  openSummaries.sort((a, b) => b.totalCost - a.totalCost);
  closedSummaries.sort((a, b) => b.realizedPL - a.realizedPL);
  transactionSummaries.sort(
    (a, b) => b.totalTransactions - a.totalTransactions || a.symbol.localeCompare(b.symbol)
  );

  return { openSummaries, closedSummaries, transactionSummaries };
}
