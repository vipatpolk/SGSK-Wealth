#!/usr/bin/env node
/**
 * Generates native iOS (SwiftUI) and Android (Jetpack Compose) color token files
 * from packages/design-tokens/src/*.css.
 *
 * Usage: node scripts/export-native-tokens.mjs
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');

const TOKENS_DIR = path.join(ROOT, 'packages/design-tokens/src');
const IOS_OUT = path.join(ROOT, 'apps/ios/SGSKWealth/DesignSystem/SgskTokens.swift');
const ANDROID_OUT = path.join(
  ROOT,
  'apps/android/app/src/main/java/com/sgsk/wealth/mobile/ui/theme/SgskTokens.kt',
);

const COLOR_TOKEN_KEYS = [
  // Surfaces & text
  '--color-surface',
  '--color-surface-raised',
  '--color-surface-overlay',
  '--color-text-primary',
  '--color-text-secondary',
  '--color-text-muted',
  '--color-border',
  '--color-border-subtle',
  '--color-border-hover',
  '--color-primary',
  '--color-primary-soft',
  '--color-accent',
  '--color-accent-soft',
  '--color-secondary',
  '--color-secondary-soft',
  '--color-card-hover',
  '--color-row-hover',
  // Financial P&L
  '--color-pl-positive',
  '--color-pl-positive-soft',
  '--color-pl-positive-border',
  '--color-pl-negative',
  '--color-pl-negative-soft',
  '--color-pl-negative-border',
  '--color-financial-warning',
  '--color-financial-warning-soft',
  '--color-financial-warning-border',
  '--color-financial-info',
  '--color-financial-info-soft',
  '--color-financial-dividend',
  '--color-financial-neutral',
  // Asset classes
  '--color-asset-us-stocks',
  '--color-asset-us-stocks-soft',
  '--color-asset-thai-stocks',
  '--color-asset-thai-stocks-soft',
  '--color-asset-mutual-funds',
  '--color-asset-mutual-funds-soft',
  '--color-asset-provident-fund',
  '--color-asset-provident-fund-soft',
  '--color-asset-crypto',
  '--color-asset-crypto-soft',
  '--color-asset-cash-fixed-income',
  '--color-asset-cash-fixed-income-soft',
  '--color-asset-gold',
  '--color-asset-gold-soft',
];

function stripComments(css) {
  return css.replace(/\/\*[\s\S]*?\*\//g, '');
}

function parseDeclarations(blockBody) {
  const map = new Map();
  for (const raw of blockBody.split(';')) {
    const idx = raw.indexOf(':');
    if (idx === -1) continue;
    const key = raw.slice(0, idx).trim();
    const val = raw.slice(idx + 1).trim();
    if (key.startsWith('--') && val) {
      map.set(key, val);
    }
  }
  return map;
}

function extractThemeMaps(cssFiles) {
  const dark = new Map();
  const light = new Map();
  const blockRegex = /([^{}]+)\{([^{}]*)\}/g;

  for (const file of cssFiles) {
    const css = stripComments(fs.readFileSync(file, 'utf8'));
    let match;
    while ((match = blockRegex.exec(css)) !== null) {
      const selector = match[1].trim();
      const decls = parseDeclarations(match[2]);
      const targetsDark =
        selector.includes('[data-theme="dark"]') ||
        (!selector.includes('[data-theme="light"]') && selector.includes(':root'));
      const targetsLight =
        selector.includes('[data-theme="light"]') ||
        (!selector.includes('[data-theme="dark"]') && selector.includes(':root'));

      if (targetsDark) {
        for (const [k, v] of decls) dark.set(k, v);
      }
      if (targetsLight) {
        for (const [k, v] of decls) light.set(k, v);
      }
    }
  }
  return { dark, light };
}

function resolveValue(key, map, depth = 0) {
  if (depth > 8) return null;
  const raw = map.get(key);
  if (!raw) return null;
  const varMatch = /^var\(\s*(--[a-z0-9-]+)\s*\)$/i.exec(raw);
  if (varMatch) {
    return resolveValue(varMatch[1], map, depth + 1);
  }
  return raw;
}

function parseColor(raw) {
  if (!raw) throw new Error('Missing color value');
  const hexMatch = /^#([0-9a-fA-F]{6})$/.exec(raw.trim());
  if (hexMatch) {
    const hex = hexMatch[1].toUpperCase();
    return {
      r: parseInt(hex.slice(0, 2), 16),
      g: parseInt(hex.slice(2, 4), 16),
      b: parseInt(hex.slice(4, 6), 16),
      a: 1,
      hex,
    };
  }
  const rgbaMatch = /^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*(?:,\s*([0-9.]+)\s*)?\)$/i.exec(
    raw.trim(),
  );
  if (rgbaMatch) {
    const r = Number(rgbaMatch[1]);
    const g = Number(rgbaMatch[2]);
    const b = Number(rgbaMatch[3]);
    const a = rgbaMatch[4] !== undefined ? Number(rgbaMatch[4]) : 1;
    const hex = [r, g, b].map((v) => v.toString(16).padStart(2, '0').toUpperCase()).join('');
    return { r, g, b, a, hex };
  }
  throw new Error(`Unsupported CSS color format: ${raw}`);
}

function toCamelCase(cssVar) {
  return cssVar
    .replace(/^--color-/, '')
    .replace(/-([a-z0-9])/g, (_, ch) => ch.toUpperCase());
}

function swiftColorExpr(c) {
  const alphaStr = c.a === 1 ? '1.0' : String(Number(c.a.toFixed(3)));
  return `Color(hex: 0x${c.hex}, alpha: ${alphaStr})`;
}

function kotlinColorExpr(c) {
  const alphaByte = Math.round(c.a * 255)
    .toString(16)
    .padStart(2, '0')
    .toUpperCase();
  return `Color(0x${alphaByte}${c.hex})`;
}

function buildSwift(darkResolved, lightResolved) {
  const fields = COLOR_TOKEN_KEYS.map((k) => `    public let ${toCamelCase(k)}: Color`).join('\n');
  const darkInit = COLOR_TOKEN_KEYS.map(
    (k) => `        ${toCamelCase(k)}: ${swiftColorExpr(darkResolved.get(k))}`,
  ).join(',\n');
  const lightInit = COLOR_TOKEN_KEYS.map(
    (k) => `        ${toCamelCase(k)}: ${swiftColorExpr(lightResolved.get(k))}`,
  ).join(',\n');

  return `// AUTO-GENERATED by scripts/export-native-tokens.mjs from packages/design-tokens/src/*.css.
// Do not edit manually. Run \`npm run tokens:native\` to regenerate.

import SwiftUI

public struct SgskThemePalette: Sendable {
${fields}
}

public enum SgskTokens {
    public static let dark = SgskThemePalette(
${darkInit}
    )

    public static let light = SgskThemePalette(
${lightInit}
    )
}

public extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

private struct SgskThemeKey: EnvironmentKey {
    static let defaultValue: SgskThemePalette = SgskTokens.dark
}

public extension EnvironmentValues {
    var sgskTheme: SgskThemePalette {
        get { self[SgskThemeKey.self] }
        set { self[SgskThemeKey.self] = newValue }
    }
}
`;
}

function buildKotlin(darkResolved, lightResolved) {
  const fields = COLOR_TOKEN_KEYS.map((k) => `    val ${toCamelCase(k)}: Color`).join(',\n');
  const darkInit = COLOR_TOKEN_KEYS.map(
    (k) => `    ${toCamelCase(k)} = ${kotlinColorExpr(darkResolved.get(k))}`,
  ).join(',\n');
  const lightInit = COLOR_TOKEN_KEYS.map(
    (k) => `    ${toCamelCase(k)} = ${kotlinColorExpr(lightResolved.get(k))}`,
  ).join(',\n');

  return `// AUTO-GENERATED by scripts/export-native-tokens.mjs from packages/design-tokens/src/*.css.
// Do not edit manually. Run \`npm run tokens:native\` to regenerate.

package com.sgsk.wealth.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SgskColorPalette(
${fields}
)

val DarkSgskColors = SgskColorPalette(
${darkInit}
)

val LightSgskColors = SgskColorPalette(
${lightInit}
)

val LocalSgskColors = staticCompositionLocalOf { DarkSgskColors }

@Composable
fun SgskWealthTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkSgskColors else LightSgskColors
    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.surface,
            surface = palette.surfaceRaised,
            surfaceVariant = palette.surfaceOverlay,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.plNegative,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            secondary = palette.secondary,
            background = palette.surface,
            surface = palette.surfaceRaised,
            surfaceVariant = palette.surfaceOverlay,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.plNegative,
        )
    }

    CompositionLocalProvider(LocalSgskColors provides palette) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content,
        )
    }
}
`;
}

function main() {
  const cssFiles = [
    path.join(TOKENS_DIR, 'primitives.css'),
    path.join(TOKENS_DIR, 'semantic.css'),
    path.join(TOKENS_DIR, 'financial.css'),
    path.join(TOKENS_DIR, 'assets.css'),
  ];

  const { dark, light } = extractThemeMaps(cssFiles);
  const darkResolved = new Map();
  const lightResolved = new Map();

  for (const key of COLOR_TOKEN_KEYS) {
    const dRaw = resolveValue(key, dark);
    const lRaw = resolveValue(key, light);
    if (!dRaw) throw new Error(`Missing dark token: ${key}`);
    if (!lRaw) throw new Error(`Missing light token: ${key}`);
    darkResolved.set(key, parseColor(dRaw));
    lightResolved.set(key, parseColor(lRaw));
  }

  for (const outPath of [IOS_OUT, ANDROID_OUT]) {
    fs.mkdirSync(path.dirname(outPath), { recursive: true });
  }
  fs.writeFileSync(IOS_OUT, buildSwift(darkResolved, lightResolved), 'utf8');
  fs.writeFileSync(ANDROID_OUT, buildKotlin(darkResolved, lightResolved), 'utf8');
  console.log(`[export-native-tokens] Generated ${COLOR_TOKEN_KEYS.length} tokens -> SwiftUI & Jetpack Compose`);
}

main();
