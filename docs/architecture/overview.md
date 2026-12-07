# SGSK-Wealth Architecture Overview

## 1. Monorepo Package & App Map

```text
SGSK-Wealth/
├── packages/
│   ├── contracts/          # @sgsk-wealth/contracts: Framework-free DTOs, ApiResult<T>, AppLang, AppTheme
│   ├── design-tokens/      # @sgsk-wealth/design-tokens: Layered CSS tokens (primitives, semantic, financial, assets, components)
│   └── domain/             # @sgsk-wealth/domain: FIFO calculator, TVM, rebalance, CSV, filters & pure formatters (incl. getSecondaryCurrency / convertToSecondaryCurrency)
├── apps/
│   ├── web/                # @sgsk-wealth/web: Nuxt 4 + Vue 3 SPA (Tailwind v4, desktop sidebar + mobile dock)
│   ├── ios/                # Native SwiftUI iOS app (XcodeGen + SPM, Swift 6, iOS 17+)
│   └── android/            # Native Jetpack Compose Android app (Gradle 9 + Material 3, compileSdk 36)
├── backend/                # sgsk-backend: Rust Axum 0.8 REST API, FIFO engine, market data & Supabase JWT/JWKS guard
├── crates/                 # Modular Rust workspace crates (common, domain, financial-engine, application, database, integrations, api)
├── e2e/                    # sgsk-wealth-e2e: Spring Boot 4.1, Cucumber-JVM, Playwright, Appium, Rest Assured & Allure
├── fixtures/accounting/    # Language-neutral FIFO & CSV parity fixtures shared across Rust and TypeScript
└── docs/                   # architecture/, decisions/, operations/
```

Architectural boundaries are enforced automatically by `npm run lint:boundaries` ([scripts/check-boundaries.mjs](../../scripts/check-boundaries.mjs)):
- `packages/contracts/src` and `packages/domain/src` cannot import Nuxt/Vue, Capacitor, Supabase, `apps/`, or `backend/`, nor reference DOM globals (`window.`, `document.`, `localStorage.`, `sessionStorage.`).
- `packages/contracts/src` cannot depend on `packages/domain`.
- Neither `apps/` nor `packages/` can import from `backend/`.

### Shared Cross-Platform UI & Brand Assets

- **Dual-Currency Display (`@sgsk-wealth/domain`, `apps/web/`, `apps/ios/`, `apps/android/`)**: `getSecondaryCurrency` and `convertToSecondaryCurrency` in `packages/domain/src/format.utils.ts` compute converted `THB` ↔ `USD` equivalents without UI dependencies, while `SecondaryCurrency.vue` (`<SecondaryCurrency>`) and native Swift/Kotlin formatters render consistent, privacy-mask-aware secondary values across Web, iOS, and Android.
- **Unified Brand Logo Favicons**: `apps/web/public/` ships `brand-logo.png`, `favicon.svg`, and multi-size `favicon.ico` (16×16, 32×32, 48×48), and native design tokens / i18n are exported via `npm run mobile:tokens`.

---

## 2. Trust Boundaries & Request Flow

```mermaid
flowchart LR
    WebApp["apps/web\n(Nuxt 4 SPA)"] -->|"/api/backend/* (X-API-Key unset on client)"| VercelEdge["Vercel Edge\n(Injects X-API-Key Header)"]
    MobileApp["apps/ios & apps/android\n(SwiftUI & Jetpack Compose)"] -->|"HTTPS + X-App-Source + Bearer JWT"| Backend
    VercelEdge -->|"Forwarded Request"| Backend["Rust Axum Backend\n(backend/src/ + crates/*)"]

    subgraph "Client Boundaries (Web Composables + Native Swift/Kotlin Domain)"
        Coordinator["usePortfolioData / PortfolioStore / PortfolioRepository"] --> CloudProv["Cloud API (/portfolio/*)"]
        Coordinator --> LocalProv["Local FIFO Engine (@sgsk-wealth/domain, FifoEngine.swift, FifoEngine.kt)"]
        LocalProv --> Storage["Browser localStorage / iOS UserDefaults / Android DataStore"]
    end

    subgraph "Backend Ports & Adapters (AppState)"
        Backend --> AuthGuard["ApiKeyAuth + SupabaseTokenVerifier"]
        AuthGuard -->|"IdentityProfilePort"| Supabase[("Supabase Auth / JWKS / PostgREST")]
        Backend -->|"TransactionSheetPort"| Sheets[("Google Sheets CSV Export")]
        Backend -->|"MarketPricePort"| Market[("Yahoo Finance / Binance TH / SET")]
        Backend -->|"FundNavPort"| SEC[("Thailand SEC Open Data APIs")]
    end
```

---

## 3. Backend Grouped State & Ports (`backend/src/state.rs` & `backend/src/ports.rs`)

`AppState` groups dependencies cleanly into four domain structs:
- `infra: InfrastructureDeps` — `settings`, `http` (`HttpResources` with per-upstream semaphores), `cache` (`TTLCache`), `singleflight` (`AsyncSingleflight`)
- `identity: IdentityDeps` — `token_verifier` (`SupabaseTokenVerifier` using `IdentityProfilePort`)
- `market_data: MarketDataDeps` — `nav_service`, `price_service`, `icon_service`
- `portfolio: PortfolioDeps` — `share_lot_service`, `valuation_service`, `performance_service`, `allocation_service`, `dividend_service`, `tools_service`

| Port Trait (`ports.rs`) | Production Adapter | Injected Services |
|---|---|---|
| `TransactionSheetPort` | `GoogleSheetsAdapter` | `ShareLotService` |
| `MarketPricePort` | `PriceServicePortAdapter` | `ValuationService`, `DividendService` |
| `FundNavPort` | `NavServicePortAdapter` | `ValuationService`, `DividendService` |
| `IdentityProfilePort` | `SupabaseProfileAdapter` | `SupabaseTokenVerifier` |

`AppState::with_ports(...)` allows deterministic offline integration tests ([test_offline_ports_and_use_cases.rs](../../backend/tests/test_offline_ports_and_use_cases.rs)) without live external HTTP traffic.

---

## 4. 19-Route Authorization Matrix

Note: Every router is mounted at root (`/`) and nested under `/api/backend/*`.

| # | Method & Path | API Key (`ApiKeyAuth`) | User / Owner Guard | Notes |
|---|---|---|---|---|
| 1 | `GET /` | Required | — | Health check (`Welcome to SGSKBackend!`) |
| 2 | `GET /auth/me` | Required | `OptionalCurrentUser` | Returns `authenticated`, `role`, `canViewCloudPortfolio`, `portfolioSource` |
| 3 | `GET /share-lot/sheet/{tab_id}` | Required | `RequirePortfolioAuthorizedUser` | `200` on valid tab or `Invalid tab id`; `502`/`503` on upstream failure |
| 4 | `GET /share-lot/sheets` | Required | `RequirePortfolioAuthorizedUser` | Aggregates all non-empty `ASSET_TABS`; `502`/`503` if all upstream tabs fail |
| 5 | `GET /portfolio/holdings` | Required | `RequirePortfolioAuthorizedUser` | Valued holdings & lots; `502`/`503` on upstream error (`200` for `Invalid tab id`) |
| 6 | `GET /portfolio/performance` | Required | `RequirePortfolioAuthorizedUser` | Multi-timeframe performance; `502`/`503` on upstream error |
| 7 | `POST /portfolio/allocation` | Required | `RequirePortfolioAuthorizedUser` | Allocation & rebalance targets; `422` invalid JSON; `502`/`503` upstream |
| 8 | `GET /portfolio/dividend` | Required | `RequirePortfolioAuthorizedUser` | Dividend & YOC analytics; `502`/`503` on upstream error |
| 9 | `POST /portfolio/tools/simulate` | Required | Conditional (`OptionalCurrentUser`) | Open when `initialPosition` is supplied; requires owner if looking up by `symbol` |
| 10 | `POST /portfolio/tools/solve-target` | Required | Conditional (`OptionalCurrentUser`) | Open when `initialPosition` is supplied; requires owner if looking up by `symbol` |
| 11 | `POST /portfolio/tools/tvm` | Required | — | Pure TVM solver (guest-accessible) |
| 12 | `POST /portfolio/tools/rebalance` | Required | `RequirePortfolioAuthorizedUser` | Uses portfolio holdings for rebalancing |
| 13 | `POST /price/fetch-prices` | Required | — | Batch quotes & USD/THB FX (`<= 50` summaries, else `422`) |
| 14 | `GET /price/exchange-rate` | Required | — | Spot FX rate lookup |
| 15 | `POST /nav/fetch` | Required | — | Batch mutual fund NAV lookup (`<= 50` symbols, else `422`) |
| 16 | `GET /nav/factsheet` | Required | — | SEC Mutual Fund / PVD factsheet aggregation |
| 17 | `GET /icon/meta/{*symbol}` | Public | — | Exempt from direct-access block on backend hosts |
| 18 | `GET /icon` | Public | — | Query-param icon image (`Cache-Control: public, max-age=86400`) |
| 19 | `GET /icon/{*symbol}` | Public | — | Path-param icon image (`Cache-Control: public, max-age=86400`) |

---

## 5. Backend Cache TTL Inventory (`TTLCache`)

Default capacity is `2000` entries per `TTLCache` instance (`state.rs`: general `cache` defaults to `60s`; `icon_cache` defaults to `86400s`). All cache keys use `AsyncSingleflight` on cache miss to coalesce concurrent upstream fetches.

| Cache Key / Domain | TTL (Seconds) | Source Location |
|---|---|---|
| `sheet_{tab_id}`, `sheet_all` | `120s` | `backend/src/features/portfolio/services/share_lot_service.rs` |
| `dividend_{tab_id}_{currency}` | `120s` | `backend/src/features/dividends/services/dividend_service.rs` |
| `valuation_{tab_id}_{currency}`, `valuation_base_{tab_id}` | `60s` | `backend/src/features/portfolio/services/valuation_service.rs` |
| `perf_*` (performance analytics) | `60s` | `backend/src/features/portfolio/services/performance_service.rs` |
| `supabase_jwks::{url}` | `600s` | `backend/src/utils/supabase_auth.rs` |
| `supabase_user_token::*`, `supabase_profile_flags::{user_id}` | `60s` | `backend/src/utils/supabase_auth.rs` |
| Stock / crypto quote lookups | `60s` | `backend/src/features/market_data/services/price_service.rs` |
| Binance TH ticker array | `30s` | `backend/src/features/market_data/services/price_service.rs` |
| USD/THB FX rate | `300s` | `backend/src/features/market_data/services/price_service.rs` |
| Yahoo historical dividends | `3600s` | `backend/src/features/market_data/services/price_service.rs` |
| SET listed companies catalog | `86400s` | `backend/src/features/market_data/services/price_service.rs` |
| SEC mutual fund NAV | `1800s` | `backend/src/features/market_data/services/nav_service.rs` |
| SEC factsheet / fund dividends / error negative cache | `3600s` | `backend/src/features/market_data/services/nav_service.rs` |
| SEC PVD policy map / AMC & fund metadata | `86400s` | `backend/src/features/market_data/services/nav_service.rs` |
| SEC factsheet hash index | `604800s` | `backend/src/features/market_data/services/nav_service.rs` |
| Resolved symbol icon image & metadata (`icon_cache`) | `86400s` (`3600s` negative) | `backend/src/features/market_data/services/icon_service.rs` |
