import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';

const WEB_DIR = path.resolve(__dirname, '..');
const APP_DIR = path.join(WEB_DIR, 'app');
const PUBLIC_DIR = path.join(WEB_DIR, 'public');

describe('Nuxt SSR prerendering & SEO configuration', () => {
  it('enables ssr: true and nitro.prerender routes in nuxt.config.ts', () => {
    const cfg = fs.readFileSync(path.join(WEB_DIR, 'nuxt.config.ts'), 'utf8');
    expect(cfg).toContain('ssr: true');
    expect(cfg).not.toContain('ssr: false');
    expect(cfg).toContain('prerender:');
    expect(cfg).toContain('crawlLinks: true');
    for (const route of ['/', '/holdings', '/analytics', '/dividends', '/transactions', '/tools', '/auth/callback']) {
      expect(cfg).toContain(`'${route}'`);
    }
  });

  it('provides robots.txt and sitemap.xml in public/', () => {
    const robots = fs.readFileSync(path.join(PUBLIC_DIR, 'robots.txt'), 'utf8');
    expect(robots).toContain('User-agent: *');
    expect(robots).toContain('Allow: /');
    expect(robots).toContain('Disallow: /api/');
    expect(robots).toContain('Disallow: /auth/');
    expect(robots).toContain('Sitemap: https://sgsk-wealth.vercel.app/sitemap.xml');

    const sitemap = fs.readFileSync(path.join(PUBLIC_DIR, 'sitemap.xml'), 'utf8');
    for (const loc of [
      'https://sgsk-wealth.vercel.app/',
      'https://sgsk-wealth.vercel.app/holdings',
      'https://sgsk-wealth.vercel.app/analytics',
      'https://sgsk-wealth.vercel.app/dividends',
      'https://sgsk-wealth.vercel.app/transactions',
      'https://sgsk-wealth.vercel.app/tools',
    ]) {
      expect(sitemap).toContain(`<loc>${loc}</loc>`);
    }
  });

  it('defines useSeoMeta on every page and noindex on auth/callback', () => {
    const pages = ['index.vue', 'holdings.vue', 'analytics.vue', 'dividends.vue', 'transactions.vue', 'tools.vue'];
    for (const page of pages) {
      const src = fs.readFileSync(path.join(APP_DIR, 'pages', page), 'utf8');
      expect(src).toContain('useSeoMeta(');
      expect(src).toContain("rel: 'canonical'");
    }
    const callbackSrc = fs.readFileSync(path.join(APP_DIR, 'pages/auth/callback.vue'), 'utf8');
    expect(callbackSrc).toContain('useSeoMeta(');
    expect(callbackSrc).toContain("robots: 'noindex, nofollow'");
  });

  it('does not block SSR prerendering with LoadingScreen in default layout', () => {
    const layoutSrc = fs.readFileSync(path.join(APP_DIR, 'layouts/default.vue'), 'utf8');
    expect(layoutSrc).not.toContain('v-if="!authState.initialized"');
    expect(layoutSrc).toContain('hydrateUserSettings()');
    expect(layoutSrc).toContain('hydrateLocalPortfolio()');
  });
});
