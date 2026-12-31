import { describe, it, expect } from 'vitest';
import {
  getQuantityFormat,
  displaySymbol,
  toYahooSymbol,
  getPriceFormat,
  getSymbolColor,
  isThaiMarketAsset,
  getSymbolName,
  resolveDisplaySymbolName,
  resolveSymbolName,
  convertCurrency,
  getAssetType,
  getAssetTypeLabel,
  getAssetTypeClass,
  getAssetColor,
  normalizeAssetType,
  getUnitLabel,
  getUnitLabelSingular,
  generateAssetTypeOptions,
  getSecondaryCurrency,
  convertToSecondaryCurrency,
} from '../format.utils';

describe('FormatUtils', () => {
  describe('getQuantityFormat', () => {
    it('should format crypto quantities with up to 10 decimals', () => {
      expect(getQuantityFormat('BTC.CRYPTO')).toBe('1.0-10');
      expect(getQuantityFormat('ETH.CRYPTO')).toBe('1.0-10');
      expect(getQuantityFormat('ADA', 'crypto')).toBe('1.0-10');
    });

    it('should format stock quantities with up to 7 decimals', () => {
      expect(getQuantityFormat('AAPL')).toBe('1.0-7');
      expect(getQuantityFormat('PTT.BK')).toBe('1.0-7');
      expect(getQuantityFormat('ES-GTECHSSF.FUND')).toBe('1.0-7');
      expect(getQuantityFormat('ES-GTECHSSF.BKFUND')).toBe('1.0-7');
    });
  });

  describe('toYahooSymbol', () => {
    it('should convert dot share classes to hyphens for US stocks', () => {
      expect(toYahooSymbol('BRK.B')).toBe('BRK-B');
      expect(toYahooSymbol('BRK.A')).toBe('BRK-A');
      expect(toYahooSymbol('BF.B')).toBe('BF-B');
      expect(toYahooSymbol('BF.A')).toBe('BF-A');
    });

    it('should convert slash share classes to hyphens', () => {
      expect(toYahooSymbol('BRK/B')).toBe('BRK-B');
    });

    it('should preserve Thai stock .BK suffix', () => {
      expect(toYahooSymbol('PTT.BK')).toBe('PTT.BK');
      expect(toYahooSymbol('3BBIF.BK')).toBe('3BBIF.BK');
      expect(toYahooSymbol('CPF.BK')).toBe('CPF.BK');
    });

    it('should strip .FUND, .BKFUND, and .CRYPTO suffixes', () => {
      expect(toYahooSymbol('ES-GTECHSSF.FUND')).toBe('ES-GTECHSSF');
      expect(toYahooSymbol('SCBSFF.FUND')).toBe('SCBSFF');
      expect(toYahooSymbol('ES-GTECHSSF.BKFUND')).toBe('ES-GTECHSSF');
      expect(toYahooSymbol('SCBSFF.BKFUND')).toBe('SCBSFF');
      expect(toYahooSymbol('BTC.CRYPTO')).toBe('BTC');
    });

    it('should preserve regular stock symbols', () => {
      expect(toYahooSymbol('AAPL')).toBe('AAPL');
      expect(toYahooSymbol('VOO')).toBe('VOO');
      expect(toYahooSymbol('NVDA')).toBe('NVDA');
      expect(toYahooSymbol('USDTHB=X')).toBe('USDTHB=X');
      expect(toYahooSymbol('^GSPC')).toBe('^GSPC');
    });

    it('should handle empty or whitespace symbols', () => {
      expect(toYahooSymbol('')).toBe('');
      expect(toYahooSymbol('   ')).toBe('');
    });
  });

  describe('displaySymbol', () => {
    it('should strip .BK suffix', () => {
      expect(displaySymbol('PTT.BK')).toBe('PTT');
    });

    it('should strip .CRYPTO suffix', () => {
      expect(displaySymbol('BTC.CRYPTO')).toBe('BTC');
    });

    it('should strip .FUND and .BKFUND suffixes', () => {
      expect(displaySymbol('ES-GTECHSSF.FUND')).toBe('ES-GTECHSSF');
      expect(displaySymbol('SCBSFF.FUND')).toBe('SCBSFF');
      expect(displaySymbol('SCBGOLDH-SSF.FUND')).toBe('SCBGOLDH-SSF');
      expect(displaySymbol('UGSTAR-SSF-D.FUND')).toBe('UGSTAR-SSF-D');
      expect(displaySymbol('ES-GTECHSSF.BKFUND')).toBe('ES-GTECHSSF');
      expect(displaySymbol('SCBSFF.BKFUND')).toBe('SCBSFF');
      expect(displaySymbol('SCBGOLDH-SSF.BKFUND')).toBe('SCBGOLDH-SSF');
      expect(displaySymbol('UGSTAR-SSF-D.BKFUND')).toBe('UGSTAR-SSF-D');
    });

    it('should leave regular symbols intact', () => {
      expect(displaySymbol('AAPL')).toBe('AAPL');
      expect(displaySymbol('VOO')).toBe('VOO');
      expect(displaySymbol('ETH')).toBe('ETH');
      expect(displaySymbol('ADA')).toBe('ADA');
    });
  });

  describe('getPriceFormat', () => {
    it('should return 1.2-2 for crypto', () => {
      expect(getPriceFormat('BTC.CRYPTO')).toBe('1.2-2');
      expect(getPriceFormat('ETH.CRYPTO')).toBe('1.2-2');
      expect(getPriceFormat('ADA', 'crypto')).toBe('1.2-2');
    });

    it('should return 1.2-4 for stocks and funds', () => {
      expect(getPriceFormat('AAPL')).toBe('1.2-4');
      expect(getPriceFormat('ES-GTECHSSF.FUND')).toBe('1.2-4');
      expect(getPriceFormat('ES-GTECHSSF.BKFUND')).toBe('1.2-4');
    });
  });

  describe('getSymbolColor', () => {
    it('should return a valid 6-digit hex color for any symbol', () => {
      const hexPattern = /^#[0-9a-f]{6}$/i;
      expect(getSymbolColor('AAPL')).toMatch(hexPattern);
      expect(getSymbolColor('BTC.CRYPTO')).toMatch(hexPattern);
      expect(getSymbolColor('PTT.BK')).toMatch(hexPattern);
      expect(getSymbolColor('ES-GTECHSSF.FUND')).toMatch(hexPattern);
      expect(getSymbolColor('ES-GTECHSSF.BKFUND')).toMatch(hexPattern);
      expect(getSymbolColor('UNKNOWN_SYM_12345')).toMatch(hexPattern);
    });

    it('should be deterministic and consistent for the same symbol regardless of suffix or casing', () => {
      expect(getSymbolColor('BTC.CRYPTO')).toBe(getSymbolColor('BTC'));
      expect(getSymbolColor('btc.crypto')).toBe(getSymbolColor('BTC'));
      expect(getSymbolColor('PTT.BK')).toBe(getSymbolColor('PTT'));
      expect(getSymbolColor('ES-GTECHSSF.FUND')).toBe(getSymbolColor('ES-GTECHSSF'));
      expect(getSymbolColor('ES-GTECHSSF.BKFUND')).toBe(getSymbolColor('ES-GTECHSSF'));
      expect(getSymbolColor('AAPL')).toBe(getSymbolColor('aapl'));
    });

    it('should fallback gracefully for empty symbols', () => {
      expect(getSymbolColor('')).toBe('#6366f1');
    });
  });

  describe('getSymbolName', () => {
    it('should return empty string when rawName is empty or missing', () => {
      expect(getSymbolName('AAPL')).toBe('');
      expect(getSymbolName('AAPL', '')).toBe('');
      expect(getSymbolName('AAPL', '   ')).toBe('');
    });

    it('should strip internal suffixes when rawName equals raw symbol', () => {
      expect(getSymbolName('BTC.CRYPTO', 'BTC.CRYPTO')).toBe('BTC');
      expect(getSymbolName('SCBSFF.FUND', 'SCBSFF.FUND')).toBe('SCBSFF');
    });

    it('should preserve formatted raw name provided from API', () => {
      expect(getSymbolName('AAPL', 'Apple Inc.')).toBe('Apple Inc.');
      expect(getSymbolName('SCBSFF', 'SCB Short Term Fixed Income Fund')).toBe('SCB Short Term Fixed Income Fund');
      expect(getSymbolName('SCBSFF.FUND', 'SCB Short Term Fixed Income Fund')).toBe('SCB Short Term Fixed Income Fund');
      expect(getSymbolName('SCBSFF.BKFUND', 'SCB Short Term Fixed Income Fund')).toBe('SCB Short Term Fixed Income Fund');
      expect(getSymbolName('BTC', 'Bitcoin')).toBe('Bitcoin');
    });

    it('should format all-caps raw names to proper case dynamically', () => {
      expect(getSymbolName('TSLA', 'TESLA, INC.')).toBe('Tesla, Inc.');
      expect(getSymbolName('NVDA', 'NVIDIA CORPORATION')).toBe('Nvidia Corporation');
    });

    it('should format raw name with prefix stripping for Thai stocks dynamically', () => {
      expect(getSymbolName('PTT.BK', 'PTT_PETROLEUM PUBLIC')).toBe('Petroleum Public');
      expect(getSymbolName('TISCO.BK', 'TISCO_TISCO FINANCIAL GROUP')).toBe('Tisco Financial Group');
    });

    it('should dynamically strip pair and currency suffixes from crypto names', () => {
      expect(getSymbolName('BTC.CRYPTO', 'Bitcoin USD')).toBe('Bitcoin');
      expect(getSymbolName('PAXG.CRYPTO', 'PAX Gold USD')).toBe('PAX Gold');
      expect(getSymbolName('ADA.CRYPTO', 'Cardano USD')).toBe('Cardano');
      expect(getSymbolName('USDT.CRYPTO', 'Tether USD')).toBe('Tether');
      expect(getSymbolName('DOT.CRYPTO', 'Polkadot USDT')).toBe('Polkadot');
    });

    it('should resolve Thai name dynamically for Thai stocks and mutual funds in TH mode and keep non-Thai assets in English', () => {
      expect(isThaiMarketAsset('PTT.BK')).toBe(true);
      expect(isThaiMarketAsset('K-USA.FUND')).toBe(true);
      expect(isThaiMarketAsset('SCBSFF.BKFUND')).toBe(true);
      expect(isThaiMarketAsset('AAPL')).toBe(false);
      expect(isThaiMarketAsset('BTC.CRYPTO')).toBe(false);
      expect(isThaiMarketAsset('US-BOND', 'bond')).toBe(false);

      expect(
        getSymbolName('PTT.BK', 'PTT Public Company Limited', 'th', 'บริษัท ปตท. จำกัด (มหาชน)')
      ).toBe('บริษัท ปตท. จำกัด (มหาชน)');
      expect(
        getSymbolName('PTT.BK', 'PTT Public Company Limited', 'en', 'บริษัท ปตท. จำกัด (มหาชน)')
      ).toBe('PTT Public Company Limited');
      expect(
        getSymbolName('SCBSFF.FUND', 'SCB Short Term Fixed Income Fund', 'th', 'กองทุนเปิดไทยพาณิชย์ตราสารหนี้ระยะสั้น')
      ).toBe('กองทุนเปิดไทยพาณิชย์ตราสารหนี้ระยะสั้น');

      expect(getSymbolName('PTT.BK', 'PTT_PETROLEUM PUBLIC', 'th', '   ')).toBe('Petroleum Public');

      expect(getSymbolName('AAPL', 'Apple Inc.', 'th', 'ไม่ควรใช้')).toBe('Apple Inc.');
      expect(getSymbolName('BTC.CRYPTO', 'Bitcoin USD', 'th', 'ไม่ควรใช้')).toBe('Bitcoin');
      expect(getSymbolName('BND', 'Vanguard Total Bond Market ETF', 'th', 'ไม่ควรใช้', 'bond')).toBe(
        'Vanguard Total Bond Market ETF'
      );
    });

    it('should preserve uppercase acronyms inside Thai PVD and mutual fund names', () => {
      expect(
        getSymbolName('PVDMGLDH', 'นโยบายกองทุนรวมโกลด์ THB เฮดจ์', 'en', '', 'provident-fund')
      ).toBe('นโยบายกองทุนรวมโกลด์ THB เฮดจ์');
      expect(
        getSymbolName('PVDWEQ', 'นโยบายกองทุนรวมต่างประเทศ World Equity', 'en', '', 'provident-fund')
      ).toBe('นโยบายกองทุนรวมต่างประเทศ World Equity');
      expect(
        getSymbolName('SCBS&P500.FUND', 'SCB S&P 500 Index', 'th', 'กองทุนเปิดไทยพาณิชย์ หุ้นยูเอส SSF')
      ).toBe('กองทุนเปิดไทยพาณิชย์ หุ้นยูเอส SSF');
    });
  });

  describe('resolveSymbolName', () => {
    const pricesMap = new Map<string, { name?: string; nameTh?: string }>([
      ['AAPL', { name: 'Apple Inc.' }],
      ['PTT.BK', { name: 'PTT_PETROLEUM PUBLIC', nameTh: 'บริษัท ปตท. จำกัด (มหาชน)' }],
      ['BTC.CRYPTO', { name: 'Bitcoin USD' }],
      ['SCBSFF.FUND', { name: 'SCB Short Term Fixed Income Fund', nameTh: 'กองทุนเปิดไทยพาณิชย์ตราสารหนี้ระยะสั้น' }],
      ['SCBSFF.BKFUND', { name: 'SCB Short Term Fixed Income Fund' }],
    ]);

    it('should resolve exact symbol name from price map', () => {
      expect(resolveSymbolName('AAPL', pricesMap)).toBe('Apple Inc.');
      expect(resolveSymbolName('PTT.BK', pricesMap)).toBe('Petroleum Public');
    });

    it('should resolve Thai name from pricesMap in TH mode for Thai market assets only', () => {
      expect(resolveSymbolName('PTT.BK', pricesMap, 'th')).toBe('บริษัท ปตท. จำกัด (มหาชน)');
      expect(resolveSymbolName('SCBSFF.FUND', pricesMap, 'th')).toBe('กองทุนเปิดไทยพาณิชย์ตราสารหนี้ระยะสั้น');
      expect(resolveSymbolName('AAPL', pricesMap, 'th')).toBe('Apple Inc.');
      expect(resolveSymbolName('BTC', pricesMap, 'th')).toBe('Bitcoin');
    });

    it('should resolve symbol name with suffix variations fallback', () => {
      expect(resolveSymbolName('BTC', pricesMap)).toBe('Bitcoin');
      expect(resolveSymbolName('SCBSFF', pricesMap)).toBe('SCB Short Term Fixed Income Fund');
    });

    it('should return empty string if map is missing or symbol not found', () => {
      expect(resolveSymbolName('UNKNOWN', pricesMap)).toBe('');
      expect(resolveSymbolName('AAPL', undefined)).toBe('');
      expect(resolveSymbolName('', pricesMap)).toBe('');
    });
  });

  describe('convertCurrency', () => {
    it('should return same amount if from and to currencies match or both normalize to USD', () => {
      expect(convertCurrency(100, 'USD', 'USD', 35)).toBe(100);
      expect(convertCurrency(100, 'THB', 'THB', 35)).toBe(100);
      expect(convertCurrency(100, 'USDT', 'USD', 35)).toBe(100);
    });

    it('should convert USD to THB using exchange rate', () => {
      expect(convertCurrency(10, 'USD', 'THB', 35)).toBe(350);
      expect(convertCurrency(10, 'USDT', 'THB', 35)).toBe(350);
    });

    it('should convert THB to USD using exchange rate', () => {
      expect(convertCurrency(350, 'THB', 'USD', 35)).toBe(10);
    });

    it('should return original amount if exchange rate is invalid', () => {
      expect(convertCurrency(100, 'USD', 'THB', 0)).toBe(100);
      expect(convertCurrency(100, 'USD', 'THB', -1)).toBe(100);
    });
  });

  describe('getAssetType and labels', () => {
    it('should correctly identify asset types from explicit assetType string', () => {
      expect(getAssetType('us-stock')).toBe('us-stock');
      expect(getAssetType('thai-stock')).toBe('thai-stock');
      expect(getAssetType('crypto')).toBe('crypto');
      expect(getAssetType('mutual-fund')).toBe('mutual-fund');
      expect(getAssetType('bond')).toBe('bond');
      expect(getAssetType('provident-fund')).toBe('provident-fund');
    });

    it('should correctly infer asset types from symbol when assetType is missing or generic', () => {
      expect(getAssetType(undefined, 'AAPL')).toBe('us-stock');
      expect(getAssetType(undefined, 'CPALL.BK')).toBe('thai-stock');
      expect(getAssetType(undefined, 'ETH.CRYPTO')).toBe('crypto');
      expect(getAssetType(undefined, 'ES-GTECHSSF.FUND')).toBe('mutual-fund');
      expect(getAssetType(undefined, 'SCBSFF.FUND')).toBe('mutual-fund');
      expect(getAssetType(undefined, 'ES-GTECHSSF.BKFUND')).toBe('mutual-fund');
      expect(getAssetType(undefined, 'SCBSFF.BKFUND')).toBe('mutual-fund');
      expect(getAssetType(undefined, 'PVDSP500')).toBe('provident-fund');
      expect(getAssetType(undefined, 'EQ.PVD')).toBe('provident-fund');
    });

    it('should correctly identify asset types when assetType is provided from data source', () => {
      expect(getAssetType('crypto', 'BTC')).toBe('crypto');
      expect(getAssetType('crypto', 'ETH')).toBe('crypto');
      expect(getAssetType('crypto', 'ADA')).toBe('crypto');
      expect(getAssetType('mutual-fund', 'SCBGOLDH-SSF')).toBe('mutual-fund');
      expect(getAssetType('mutual-fund', 'ES-GTECHSSF')).toBe('mutual-fund');
      expect(getAssetType('Mutual Fund', 'UGSTAR-SSF-D')).toBe('mutual-fund');
      expect(getAssetType('fund', 'SCBSFF')).toBe('mutual-fund');
      expect(getAssetType('Mutual Fund', 'SCBSFF.FUND')).toBe('mutual-fund');
      expect(getAssetType('Mutual Fund', 'SCBSFF.BKFUND')).toBe('mutual-fund');
      expect(getAssetType('bond', 'BND')).toBe('bond');
      expect(getAssetType('bond', 'TLT')).toBe('bond');
      expect(getAssetType('provident-fund', 'PVDSP500')).toBe('provident-fund');
    });

    it('should return appropriate labels for display', () => {
      expect(getAssetTypeLabel('us-stock')).toBe('U.S. Stock');
      expect(getAssetTypeLabel('thai-stock')).toBe('Thai Stock');
      expect(getAssetTypeLabel('crypto')).toBe('Cryptocurrency');
      expect(getAssetTypeLabel('mutual-fund')).toBe('Mutual Fund');
      expect(getAssetTypeLabel('bond')).toBe('Bond');
      expect(getAssetTypeLabel('provident-fund')).toBe('Provident Fund');
      expect(getAssetTypeLabel(undefined, 'BTC.CRYPTO')).toBe('Cryptocurrency');
      expect(getAssetTypeLabel(undefined, 'ES-GTECHSSF.FUND')).toBe('Mutual Fund');
      expect(getAssetTypeLabel(undefined, 'ES-GTECHSSF.BKFUND')).toBe('Mutual Fund');
      expect(getAssetTypeLabel(undefined, 'PVDSP500')).toBe('Provident Fund');
      expect(getAssetTypeLabel('crypto', 'ADA')).toBe('Cryptocurrency');
      expect(getAssetTypeLabel('thai-stock', 'PTT.BK', 'th')).toBe('หุ้นไทย');
      expect(getAssetTypeLabel('mutual-fund', 'SCBSFF.FUND', 'th')).toBe('กองทุนรวม');
      expect(getAssetTypeLabel('us-stock', 'AAPL', 'th')).toBe('หุ้นสหรัฐฯ');
    });

    it('should return appropriate CSS classes', () => {
      expect(getAssetTypeClass('us-stock')).toBe('asset-type-tag asset-type-us-stock');
      expect(getAssetTypeClass('thai-stock')).toBe('asset-type-tag asset-type-thai-stock');
      expect(getAssetTypeClass('crypto')).toBe('asset-type-tag asset-type-crypto');
      expect(getAssetTypeClass('mutual-fund')).toBe('asset-type-tag asset-type-mutual-fund');
      expect(getAssetTypeClass('bond')).toBe('asset-type-tag asset-type-bond');
      expect(getAssetTypeClass('provident-fund')).toBe('asset-type-tag asset-type-provident-fund');
      expect(getAssetTypeClass(undefined, 'ES-GTECHSSF.FUND')).toBe('asset-type-tag asset-type-mutual-fund');
      expect(getAssetTypeClass(undefined, 'ES-GTECHSSF.BKFUND')).toBe('asset-type-tag asset-type-mutual-fund');
      expect(getAssetTypeClass(undefined, 'PVDSP500')).toBe('asset-type-tag asset-type-provident-fund');
    });

    it('should normalize raw type strings from Google Sheets', () => {
      expect(normalizeAssetType('Thai Stock')).toBe('thai-stock');
      expect(normalizeAssetType('U.S. Stock')).toBe('us-stock');
      expect(normalizeAssetType('Cryptocurrency')).toBe('crypto');
      expect(normalizeAssetType('Mutual Fund')).toBe('mutual-fund');
      expect(normalizeAssetType('Bond')).toBe('bond');
      expect(normalizeAssetType('bonds')).toBe('bond');
      expect(normalizeAssetType('Provident Fund')).toBe('provident-fund');
      expect(normalizeAssetType('pvd')).toBe('provident-fund');
      expect(normalizeAssetType('')).toBeNull();
    });

    it('should handle raw type string inputs in getAssetType', () => {
      expect(getAssetType('Thai Stock')).toBe('thai-stock');
      expect(getAssetType('U.S. Stock')).toBe('us-stock');
      expect(getAssetType('Cryptocurrency')).toBe('crypto');
      expect(getAssetType('Mutual Fund')).toBe('mutual-fund');
      expect(getAssetType('Bond')).toBe('bond');
      expect(getAssetType('Provident Fund')).toBe('provident-fund');
      expect(getAssetType('pvd')).toBe('provident-fund');
    });

    it('should return correct asset type brand color in getAssetColor for dark and light themes', () => {
      expect(getAssetColor('us-stock')).toBe('#60A5FA');
      expect(getAssetColor('thai-stock')).toBe('#2DD4BF');
      expect(getAssetColor('crypto')).toBe('#FB923C');
      expect(getAssetColor('mutual-fund')).toBe('#A78BFA');
      expect(getAssetColor('bond')).toBe('#94A3B8');
      expect(getAssetColor('provident-fund')).toBe('#FBBF24');
      expect(getAssetColor(undefined, 'BTC.CRYPTO')).toBe('#FB923C');
      expect(getAssetColor(undefined, 'PTT.BK')).toBe('#2DD4BF');
      expect(getAssetColor(undefined, 'PVDSP500')).toBe('#FBBF24');
      expect(getAssetColor('unknown-type')).toBe('#9ca3af');

      expect(getAssetColor('us-stock', undefined, 'light')).toBe('#2563EB');
      expect(getAssetColor('thai-stock', undefined, 'light')).toBe('#0F766E');
      expect(getAssetColor('crypto', undefined, 'light')).toBe('#C2410C');
      expect(getAssetColor('mutual-fund', undefined, 'light')).toBe('#7C3AED');
      expect(getAssetColor('bond', undefined, 'light')).toBe('#475569');
      expect(getAssetColor('provident-fund', undefined, 'light')).toBe('#A16207');
      expect(getAssetColor('unknown-type', undefined, 'light')).toBe('#475569');
    });
  });

  describe('getUnitLabel and getUnitLabelSingular', () => {
    it('should return coins/coin for cryptocurrency transactions', () => {
      expect(getUnitLabel('BTC.CRYPTO')).toBe('coins');
      expect(getUnitLabel('ETH', 'crypto')).toBe('coins');
      expect(getUnitLabelSingular('BTC.CRYPTO')).toBe('coin');
      expect(getUnitLabelSingular('ETH', 'crypto')).toBe('coin');
    });

    it('should return units/unit for mutual fund transactions', () => {
      expect(getUnitLabel('SCBSFF.FUND')).toBe('units');
      expect(getUnitLabel('SCBSFF.BKFUND')).toBe('units');
      expect(getUnitLabel('K-CHANGE', 'mutual-fund')).toBe('units');
      expect(getUnitLabelSingular('SCBSFF.FUND')).toBe('unit');
      expect(getUnitLabelSingular('SCBSFF.BKFUND')).toBe('unit');
      expect(getUnitLabelSingular('K-CHANGE', 'mutual-fund')).toBe('unit');
    });

    it('should return units/unit for provident fund transactions', () => {
      expect(getUnitLabel('PVDSP500')).toBe('units');
      expect(getUnitLabel('PVDWEQ', 'provident-fund')).toBe('units');
      expect(getUnitLabelSingular('PVDSP500')).toBe('unit');
      expect(getUnitLabelSingular('PVDWEQ', 'provident-fund')).toBe('unit');
    });

    it('should return shares/share for stock transactions', () => {
      expect(getUnitLabel('AAPL')).toBe('shares');
      expect(getUnitLabel('PTT.BK', 'thai-stock')).toBe('shares');
      expect(getUnitLabelSingular('AAPL')).toBe('share');
      expect(getUnitLabelSingular('PTT.BK', 'thai-stock')).toBe('share');
      expect(getUnitLabel('PTT.BK', 'thai-stock', 'th')).toBe('หุ้น');
      expect(getUnitLabel('SCBSFF.FUND', 'mutual-fund', 'th')).toBe('หน่วย');
      expect(getUnitLabel('BTC.CRYPTO', 'crypto', 'th')).toBe('เหรียญ');
    });
  });

  describe('generateAssetTypeOptions', () => {
    it('should generate options with counts and filter empty categories', () => {
      const items = [
        { symbol: 'AAPL', assetType: 'us-stock' },
        { symbol: 'BND', assetType: 'bond' },
        { symbol: 'TLT', assetType: 'bond' },
        { symbol: 'PVDSP500', assetType: 'provident-fund' },
      ];
      const options = generateAssetTypeOptions(items);
      expect(options).toEqual([
        { id: 'all', label: 'All Types', count: 4 },
        { id: 'us-stock', label: 'U.S. Stock', count: 1 },
        { id: 'bond', label: 'Bond', count: 2 },
        { id: 'provident-fund', label: 'Provident Fund', count: 1 },
      ]);

      const thOptions = generateAssetTypeOptions(items, 'th');
      expect(thOptions[0].label).toBe('ทุกประเภท');
      expect(thOptions[1].label).toBe('หุ้นสหรัฐฯ');
    });
  });

  describe('getSecondaryCurrency', () => {
    it('returns USD when displayCurrency is THB and THB when USD', () => {
      expect(getSecondaryCurrency('THB')).toBe('USD');
      expect(getSecondaryCurrency('USD')).toBe('THB');
    });
  });

  describe('convertToSecondaryCurrency', () => {
    it('converts THB amounts to USD and USD amounts to THB', () => {
      expect(convertToSecondaryCurrency(3500, 'THB', 35)).toBeCloseTo(100, 6);
      expect(convertToSecondaryCurrency(100, 'USD', 35)).toBeCloseTo(3500, 6);
      expect(convertToSecondaryCurrency(-700, 'THB', 35)).toBeCloseTo(-20, 6);
      expect(convertToSecondaryCurrency(-20, 'USD', 35)).toBeCloseTo(-700, 6);
      expect(convertToSecondaryCurrency(0, 'THB', 35)).toBe(0);
      expect(convertToSecondaryCurrency(0, 'USD', 35)).toBe(0);
    });

    it('returns null when exchangeRate is <= 0 or inputs are non-finite', () => {
      expect(convertToSecondaryCurrency(100, 'THB', 0)).toBeNull();
      expect(convertToSecondaryCurrency(100, 'THB', -35)).toBeNull();
      expect(convertToSecondaryCurrency(100, 'USD', Number.NaN)).toBeNull();
      expect(convertToSecondaryCurrency(100, 'USD', Number.POSITIVE_INFINITY)).toBeNull();
      expect(convertToSecondaryCurrency(Number.NaN, 'THB', 35)).toBeNull();
      expect(convertToSecondaryCurrency(Number.POSITIVE_INFINITY, 'THB', 35)).toBeNull();
    });
  });

  describe('resolveDisplaySymbolName', () => {
    it('resolves localized Thai name, English name, and strips suffixes on empty/raw fallback', () => {
      expect(
        resolveDisplaySymbolName(
          { symbol: 'PTT.BK', name: 'PTT PCL', nameTh: 'ปตท.', assetType: 'thai-stock' },
          'th'
        )
      ).toBe('ปตท.');
      expect(
        resolveDisplaySymbolName(
          { symbol: 'BTC.CRYPTO', name: 'Bitcoin USD', assetType: 'crypto' },
          'en'
        )
      ).toBe('Bitcoin');
      expect(
        resolveDisplaySymbolName({ symbol: 'SCBSFF.FUND', name: 'SCBSFF.FUND', assetType: 'mutual-fund' }, 'en')
      ).toBe('SCBSFF');
      expect(
        resolveDisplaySymbolName({ symbol: 'ETH.CRYPTO', name: '', assetType: 'crypto' }, 'en')
      ).toBe('ETH');
    });
  });
});
