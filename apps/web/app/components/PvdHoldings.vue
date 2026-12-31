<script setup lang="ts">
import type { PortfolioPosition } from '@sgsk-wealth/contracts';
import {
  convertCurrency,
  displaySymbol,
  getPriceFormat,
  getQuantityFormat,
  getSymbolColor,
  getSymbolName,
} from '@sgsk-wealth/domain';

type RiskTier = 'low' | 'moderate' | 'high' | 'very-high' | 'unknown';
type SortKey = 'value' | 'return' | 'principal' | 'units' | 'risk';

const props = withDefaults(
  defineProps<{
    positions: PortfolioPosition[];
    currency: string;
    exchangeRate: number;
    hasRate?: boolean;
    loading?: boolean;
    privacyMode?: boolean;
  }>(),
  { hasRate: true, loading: false, privacyMode: false },
);

const emit = defineEmits<{
  openFactsheet: [symbol: string, assetType: string, fundName?: string, displayName?: string, displayNameTh?: string];
  refresh: [];
}>();

const { t, language } = useI18n();
const searchQuery = ref('');
const sortBy = ref<SortKey>('value');
const sortDir = ref<'asc' | 'desc'>('desc');
const selectedSlice = ref<string | null>(null);
const collapsedGroups = ref<Record<string, boolean>>({});
const riskLevels = [1, 2, 3, 4, 5, 6, 7, 8];
const sortOptions: Array<[SortKey, string]> = [
  ['value', 'pvd.sortByValue'],
  ['return', 'pvd.sortReturnShort'],
  ['principal', 'pvd.sortByPrincipal'],
  ['units', 'pvd.sortByUnits'],
  ['risk', 'pvd.sortByRisk'],
];

function parseRisk(risk?: string | null): { code: string; score: number; label: string; tier: RiskTier } {
  const value = (risk || '').trim().toUpperCase();
  const score = Number(value.match(/(\d)/)?.[1] || 0);
  const label = score >= 1 && score <= 8 ? t(`pvd.rs.${score}`) : t('pvd.rs.unknown');
  const tier: RiskTier =
    score >= 7 ? 'very-high' : score >= 6 ? 'high' : score >= 3 ? 'moderate' : score >= 1 ? 'low' : 'unknown';
  return { code: score >= 1 ? `RS${score}` : value || 'N/A', score, label, tier };
}

function toDisplay(amount: number | undefined | null, fromCurrency: string): number {
  const n = Number(amount ?? 0);
  if (!Number.isFinite(n)) return 0;
  const from = (fromCurrency || 'THB').toUpperCase();
  const to = props.currency.toUpperCase();
  if (from === to) return n;
  return props.exchangeRate > 0 ? convertCurrency(n, from, to, props.exchangeRate) : n;
}

function slugifyAmc(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '') || 'amc';
}

const policies = computed(() => {
  const list = props.positions.filter((p) => p.assetType === 'provident-fund');
  const symbolCounts = new Map<string, number>();
  for (const p of list) {
    symbolCounts.set(p.symbol, (symbolCounts.get(p.symbol) ?? 0) + 1);
  }
  const draft = list.map((position) => {
    const from = position.currency || position.originalCurrency || 'THB';
    const holdingValue = toDisplay(position.holdingValue, from);
    const totalCost = toDisplay(position.totalCost, from);
    const employeeShares = Number(position.employeeShares || 0);
    const employerShares = Number(position.employerShares || 0);
    const explicit =
      position.employeeContribution != null ||
      position.employerMatching != null ||
      position.employeeEarnings != null ||
      position.employerEarnings != null;
    const shares = employeeShares + employerShares;
    const ratio = shares > 0 ? employeeShares / shares : 0.5;
    const fallbackEarn = holdingValue - totalCost;
    const employeePrincipal = explicit ? toDisplay(position.employeeContribution, from) : totalCost * ratio;
    const employeeEarnings = explicit ? toDisplay(position.employeeEarnings, from) : fallbackEarn * ratio;
    const employerPrincipal = explicit ? toDisplay(position.employerMatching, from) : totalCost * (1 - ratio);
    const employerEarnings = explicit ? toDisplay(position.employerEarnings, from) : fallbackEarn * (1 - ratio);
    const principal = employeePrincipal + employerPrincipal || totalCost;
    const earnings = explicit ? employeeEarnings + employerEarnings : holdingValue - totalCost;
    const name =
      getSymbolName(position.symbol, position.name || '', language.value, position.nameTh || '', position.assetType) ||
      position.policyName?.trim() ||
      position.displaySymbol ||
      displaySymbol(position.symbol);
    const amcKey = (position.pvdAmcId || position.pvdAmcName || position.pvdFundName || 'unassigned').trim();
    const amcLabel =
      (language.value === 'th'
        ? position.pvdAmcNameTh || position.pvdAmcName || position.pvdFundName
        : position.pvdAmcName || position.pvdAmcNameTh || position.pvdFundName
      )?.trim() || t('pvd.unassignedAmc');
    const amcAbbr = (position.pvdAmcAbbr || '').trim();
    const amcSlug = slugifyAmc(amcKey);
    const isCollidingSymbol = (symbolCounts.get(position.symbol) ?? 0) > 1;
    const domIdSuffix = isCollidingSymbol ? `${position.symbol}-${amcSlug}` : position.symbol;
    return {
      position,
      symbol: position.symbol,
      displaySymbol: position.displaySymbol || displaySymbol(position.symbol),
      uniqueKey: `${amcKey}::${position.symbol}`,
      domIdSuffix,
      isCollidingSymbol,
      amcKey,
      amcLabel,
      amcAbbr,
      pvdAmcName: position.pvdAmcName || '',
      pvdAmcNameTh: position.pvdAmcNameTh || '',
      name,
      nameTh: position.nameTh || '',
      color: getSymbolColor(position.symbol),
      totalShares: Number(position.totalShares || 0),
      employeeShares,
      employerShares,
      currentPrice: toDisplay(position.currentPrice, from),
      averageCost: toDisplay(position.averageCost, from),
      holdingValue,
      employeePrincipal,
      employeeEarnings,
      employeeTotal: employeePrincipal + employeeEarnings,
      employerPrincipal,
      employerEarnings,
      employerTotal: employerPrincipal + employerEarnings,
      principal,
      earnings,
      returnPct: principal > 0 ? (earnings / principal) * 100 : 0,
      pvdFundName: position.pvdFundName || '',
      policyName: position.policyName || '',
      aimcType: position.aimcType || '',
      aimcDescription: position.aimcDescription || '',
      objective: position.objective || '',
      risk: parseRisk(position.riskLevel),
    };
  });
  const totalValue = draft.reduce((acc, p) => acc + p.holdingValue, 0);
  return draft.map((p) => ({
    ...p,
    weightPct: totalValue > 0 ? (p.holdingValue / totalValue) * 100 : 0,
  }));
});

const summary = computed(() => {
  const totalValue = policies.value.reduce((acc, p) => acc + p.holdingValue, 0);
  const principal = policies.value.reduce((acc, p) => acc + p.principal, 0);
  const earnings = policies.value.reduce((acc, p) => acc + p.earnings, 0);
  const empPrincipal = policies.value.reduce((acc, p) => acc + p.employeePrincipal, 0);
  const empEarnings = policies.value.reduce((acc, p) => acc + p.employeeEarnings, 0);
  const emprPrincipal = policies.value.reduce((acc, p) => acc + p.employerPrincipal, 0);
  const emprEarnings = policies.value.reduce((acc, p) => acc + p.employerEarnings, 0);
  const empTotal = empPrincipal + empEarnings;
  const emrTotal = emprPrincipal + emprEarnings;
  const poolDenom = empTotal + emrTotal;
  const empPct = poolDenom > 0 ? (empTotal / poolDenom) * 100 : 50;
  const emprPct = poolDenom > 0 ? 100 - empPct : 50;

  const partDenom =
    Math.max(0, empPrincipal) +
    Math.max(0, empEarnings) +
    Math.max(0, emprPrincipal) +
    Math.max(0, emprEarnings);
  const toPartPct = (val: number) => (partDenom > 0 ? (Math.max(0, val) / partDenom) * 100 : 0);

  const coveredScores = new Set(policies.value.map((p) => p.risk.score).filter((s) => s > 0));
  const weightedRisk =
    totalValue > 0
      ? policies.value.reduce((acc, p) => acc + p.risk.score * p.holdingValue, 0) / totalValue
      : 0;
  const weightedRiskScore = weightedRisk > 0 ? Math.min(8, Math.max(1, Math.round(weightedRisk))) : 0;
  const weightedRiskMeta = parseRisk(weightedRiskScore > 0 ? `RS${weightedRiskScore}` : '');

  const tierMap = new Map<number, { score: number; count: number; weightPct: number; label: string }>();
  for (const pol of policies.value) {
    if (pol.risk.score <= 0) continue;
    const prev = tierMap.get(pol.risk.score) ?? {
      score: pol.risk.score,
      count: 0,
      weightPct: 0,
      label: pol.risk.label,
    };
    prev.count += 1;
    prev.weightPct += pol.weightPct;
    tierMap.set(pol.risk.score, prev);
  }
  const riskTiers = Array.from(tierMap.values()).sort((a, b) => a.score - b.score);

  const amcBadgesMap = new Map<string, { key: string; label: string; abbr: string }>();
  for (const p of policies.value) {
    if (!amcBadgesMap.has(p.amcKey)) {
      amcBadgesMap.set(p.amcKey, { key: p.amcKey, label: p.amcLabel, abbr: p.amcAbbr });
    }
  }
  const amcBadges = Array.from(amcBadgesMap.values());
  const masterFundNames = amcBadges.map((b) => b.label).join(' · ');

  return {
    totalValue,
    principal,
    earnings,
    returnPct: principal > 0 ? (earnings / principal) * 100 : 0,
    empPrincipal,
    empEarnings,
    emprPrincipal,
    emprEarnings,
    empTotal,
    emrTotal,
    empPct,
    emprPct,
    empPrincipalPct: toPartPct(empPrincipal),
    empEarningsPct: toPartPct(empEarnings),
    emprPrincipalPct: toPartPct(emprPrincipal),
    emprEarningsPct: toPartPct(emprEarnings),
    coveredScores,
    weightedRisk,
    weightedRiskMeta,
    riskTiers,
    masterFundNames,
    amcBadges,
    amcCount: amcBadges.length,
  };
});

const donutSlices = computed(() =>
  policies.value.map((p) => ({
    key: p.uniqueKey,
    label: p.isCollidingSymbol ? `${p.displaySymbol} (${p.amcAbbr || p.amcLabel})` : p.displaySymbol,
    sublabel: p.name,
    percent: p.weightPct,
    color: p.color,
    valueLabel: formatMoney(p.holdingValue, props.currency),
  })),
);

const filteredPolicies = computed(() => {
  const q = searchQuery.value.trim().toLowerCase();
  const mult = sortDir.value === 'asc' ? 1 : -1;
  return [...policies.value]
    .filter(
      (p) =>
        (!selectedSlice.value || p.uniqueKey === selectedSlice.value) &&
        (!q ||
          p.symbol.toLowerCase().includes(q) ||
          p.displaySymbol.toLowerCase().includes(q) ||
          p.name.toLowerCase().includes(q) ||
          p.nameTh.toLowerCase().includes(q) ||
          p.pvdFundName.toLowerCase().includes(q) ||
          p.amcLabel.toLowerCase().includes(q) ||
          p.pvdAmcName.toLowerCase().includes(q) ||
          p.pvdAmcNameTh.toLowerCase().includes(q) ||
          p.amcAbbr.toLowerCase().includes(q) ||
          p.aimcType.toLowerCase().includes(q) ||
          p.aimcDescription.toLowerCase().includes(q) ||
          p.risk.code.toLowerCase().includes(q) ||
          p.objective.toLowerCase().includes(q)),
    )
    .sort((a, b) => {
      if (sortBy.value === 'return') return (a.returnPct - b.returnPct) * mult;
      if (sortBy.value === 'principal') return (a.principal - b.principal) * mult;
      if (sortBy.value === 'units') return (a.totalShares - b.totalShares) * mult;
      if (sortBy.value === 'risk') return (a.risk.score - b.risk.score) * mult;
      return (a.holdingValue - b.holdingValue) * mult;
    });
});

const amcGroups = computed(() => {
  const map = new Map<string, typeof filteredPolicies.value>();
  for (const pol of filteredPolicies.value) {
    const list = map.get(pol.amcKey) ?? [];
    list.push(pol);
    map.set(pol.amcKey, list);
  }
  const totalPvdValue = summary.value.totalValue;
  return Array.from(map.entries())
    .map(([amcKey, groupPolicies]) => {
      const first = groupPolicies[0]!;
      const totalValue = groupPolicies.reduce((acc, p) => acc + p.holdingValue, 0);
      const principal = groupPolicies.reduce((acc, p) => acc + p.principal, 0);
      const earnings = groupPolicies.reduce((acc, p) => acc + p.earnings, 0);
      const empTotal = groupPolicies.reduce((acc, p) => acc + p.employeeTotal, 0);
      const emrTotal = groupPolicies.reduce((acc, p) => acc + p.employerTotal, 0);
      const masterFunds = Array.from(
        new Set(groupPolicies.map((p) => p.pvdFundName).filter((n) => n.trim().length > 0)),
      );
      return {
        amcKey,
        amcLabel: first.amcLabel,
        amcAbbr: first.amcAbbr,
        iconSymbol: first.symbol,
        iconFundName: first.pvdFundName,
        masterFunds,
        totalValue,
        principal,
        earnings,
        returnPct: principal > 0 ? (earnings / principal) * 100 : 0,
        weightPct: totalPvdValue > 0 ? (totalValue / totalPvdValue) * 100 : 0,
        empTotal,
        emrTotal,
        policies: groupPolicies,
      };
    })
    .sort((a, b) => b.totalValue - a.totalValue);
});

function toggleGroup(amcKey: string) {
  collapsedGroups.value = {
    ...collapsedGroups.value,
    [amcKey]: !collapsedGroups.value[amcKey],
  };
}

function setSort(key: SortKey) {
  if (sortBy.value === key) sortDir.value = sortDir.value === 'desc' ? 'asc' : 'desc';
  else {
    sortBy.value = key;
    sortDir.value = 'desc';
  }
}

function getPriceDigits(sym: string): number {
  return getPriceFormat(sym, 'provident-fund') === '1.2-4' ? 4 : 2;
}

function getQtyDigits(sym: string): number {
  return getQuantityFormat(sym, 'provident-fund') === '1.0-10' ? 10 : 4;
}
</script>

<template>
  <div id="pvd-holdings-screen" class="space-y-4">
    <!-- Hero Summary -->
    <section id="pvd-hero-card" class="rounded-[var(--radius-lg)] border border-[var(--color-border)] bg-[var(--color-surface-raised)] p-5 space-y-4">
      <div class="flex flex-wrap items-start justify-between gap-4 border-b border-[var(--color-border)] pb-4">
        <div class="space-y-1">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-[11px] font-semibold uppercase tracking-wider text-[var(--color-text-muted)]">{{ t('pvd.eyebrow') }}</span>
            <UiAppBadge v-for="badge in summary.amcBadges" :key="badge.key" tone="info">
              {{ badge.abbr ? `${badge.abbr} · ${badge.label}` : badge.label }}
            </UiAppBadge>
          </div>
          <div class="flex flex-wrap items-baseline gap-3">
            <h3 class="hero-total-val font-mono text-2xl font-bold text-[var(--color-text-primary)]">
              {{ formatMoney(summary.totalValue, currency) }}
            </h3>
            <SecondaryCurrency :amount="summary.totalValue" :exchange-rate="exchangeRate" :has-rate="hasRate" variant="hero" parens />
            <UiAppBadge :tone="summary.earnings >= 0 ? 'positive' : 'negative'" class="font-mono">
              {{ formatSignedMoney(summary.earnings, currency) }} ({{ formatPercent(summary.returnPct) }})
            </UiAppBadge>
          </div>
          <div class="text-xs text-[var(--color-text-muted)]">
            {{ summary.amcCount > 1
              ? t('pvd.activePoliciesWithAmcs', {
                  count: policies.length,
                  unit: policies.length === 1 ? t('pvd.policySingular') : t('pvd.policiesPlural'),
                  amcCount: summary.amcCount,
                  amcUnit: summary.amcCount === 1 ? t('pvd.amcSingular') : t('pvd.amcsPlural'),
                  currency,
                })
              : t('pvd.activePolicies', {
                  count: policies.length,
                  unit: policies.length === 1 ? t('pvd.policySingular') : t('pvd.policiesPlural'),
                  currency,
                }) }}
          </div>
        </div>
        <UiAppButton id="pvd-refresh-btn" size="sm" :disabled="loading" :title="t('pvd.refreshTitle')" @click="emit('refresh')">
          {{ loading ? t('pvd.syncingNav') : t('pvd.refreshNav') }}
        </UiAppButton>
      </div>

      <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <UiKpiStatCard
          :label="t('pvd.totalPrincipal')"
          :value="formatMoney(summary.principal, currency)"
          :subtext="t('pvd.totalPrincipalHint')"
          masked
        />
        <UiKpiStatCard
          :label="t('pvd.totalEarnings')"
          :value="formatSignedMoney(summary.earnings, currency)"
          :subtext="t('pvd.returnOnCost', { pct: formatPercent(summary.returnPct) })"
          :tone="summary.earnings >= 0 ? 'positive' : 'negative'"
          masked
        />
        <UiKpiStatCard
          :label="t('pvd.empPoolLabel', { pct: summary.empPct.toFixed(1) })"
          :value="formatMoney(summary.empTotal, currency)"
          :subtext="`${t('pvd.principalShort')} ${formatMoney(summary.empPrincipal, currency)} · ${t('pvd.earningsShort')} ${formatSignedMoney(summary.empEarnings, currency)}`"
          masked
        />
        <UiKpiStatCard
          :label="t('pvd.emprPoolLabel', { pct: summary.emprPct.toFixed(1) })"
          :value="formatMoney(summary.emrTotal, currency)"
          :subtext="`${t('pvd.principalShort')} ${formatMoney(summary.emprPrincipal, currency)} · ${t('pvd.earningsShort')} ${formatSignedMoney(summary.emprEarnings, currency)}`"
          masked
        />
      </div>

      <!-- 4-Part Fund Split Bar -->
      <div id="pvd-overall-split-bar" class="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-surface)] p-3.5 space-y-2.5">
        <div class="flex flex-wrap items-center justify-between gap-2 text-xs">
          <span class="font-semibold text-[var(--color-text-primary)]">{{ t('pvd.splitBarTitle') }}</span>
          <span class="font-mono text-[11px] text-[var(--color-text-muted)]">
            {{ t('pvd.splitRatioVs', { empPct: summary.empPct.toFixed(1), emprPct: summary.emprPct.toFixed(1) }) }}
          </span>
        </div>
        <div class="flex h-2.5 w-full overflow-hidden rounded-full bg-[var(--color-border)]">
          <div class="h-full bg-sky-500 transition-all" :style="{ width: `${summary.empPrincipalPct}%` }" />
          <div class="h-full bg-emerald-400 transition-all" :style="{ width: `${summary.empEarningsPct}%` }" />
          <div class="h-full bg-amber-500 transition-all" :style="{ width: `${summary.emprPrincipalPct}%` }" />
          <div class="h-full bg-yellow-300 transition-all" :style="{ width: `${summary.emprEarningsPct}%` }" />
        </div>
        <div class="grid grid-cols-2 gap-2 text-[11px] sm:grid-cols-4">
          <div class="flex items-center gap-1.5">
            <span class="h-2 w-2 rounded-full bg-sky-500" />
            <span class="text-[var(--color-text-secondary)]">{{ t('pvd.empContrib') }}</span>
            <span class="ml-auto font-mono font-semibold">{{ summary.empPrincipalPct.toFixed(1) }}%</span>
          </div>
          <div class="flex items-center gap-1.5">
            <span class="h-2 w-2 rounded-full bg-emerald-400" />
            <span class="text-[var(--color-text-secondary)]">{{ t('pvd.empEarningsShort') }}</span>
            <span class="ml-auto font-mono font-semibold">{{ summary.empEarningsPct.toFixed(1) }}%</span>
          </div>
          <div class="flex items-center gap-1.5">
            <span class="h-2 w-2 rounded-full bg-amber-500" />
            <span class="text-[var(--color-text-secondary)]">{{ t('pvd.emprContrib') }}</span>
            <span class="ml-auto font-mono font-semibold">{{ summary.emprPrincipalPct.toFixed(1) }}%</span>
          </div>
          <div class="flex items-center gap-1.5">
            <span class="h-2 w-2 rounded-full bg-yellow-300" />
            <span class="text-[var(--color-text-secondary)]">{{ t('pvd.emprEarningsShort') }}</span>
            <span class="ml-auto font-mono font-semibold">{{ summary.emprEarningsPct.toFixed(1) }}%</span>
          </div>
        </div>
      </div>
    </section>

    <!-- Policy Allocation Donut & Risk Spectrum -->
    <div class="grid grid-cols-1 gap-4 lg:grid-cols-12">
      <UiAppCard id="pvd-policy-allocation-card" :title="t('pvd.policyWeightTitle')" :subtitle="t('pvd.policyWeightSub')" class="lg:col-span-7">
        <UiDonutChart
          :slices="donutSlices"
          :selected-key="selectedSlice"
          :center-label="t('pvd.totalPvdCenter')"
          :center-value="formatMoney(summary.totalValue, currency)"
          @select="(key) => { selectedSlice = selectedSlice === key ? null : key; }"
        />
      </UiAppCard>

      <UiAppCard id="pvd-risk-summary-card" :title="t('pvd.secRiskTitle')" :subtitle="t('pvd.secRiskSub')" class="lg:col-span-5">
        <div class="space-y-3">
          <div v-if="summary.weightedRisk > 0" class="flex flex-wrap items-center justify-between gap-2 rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-xs">
            <span class="text-[var(--color-text-secondary)]">{{ t('pvd.weightedRiskCaption') }}</span>
            <div class="flex items-center gap-2 font-mono">
              <strong class="text-[var(--color-text-primary)]">{{ summary.weightedRisk.toFixed(1) }} / 8 · {{ summary.weightedRiskMeta.code }}</strong>
              <UiAppBadge :tone="summary.weightedRiskMeta.tier === 'high' || summary.weightedRiskMeta.tier === 'very-high' ? 'negative' : summary.weightedRiskMeta.tier === 'moderate' ? 'warning' : 'positive'">
                {{ summary.weightedRiskMeta.label }}
              </UiAppBadge>
            </div>
          </div>
          <div class="pvd-rs-scale grid grid-cols-8 gap-1">
            <div
              v-for="lvl in riskLevels"
              :key="lvl"
              class="pvd-rs-step flex h-8 items-center justify-center rounded font-mono text-[11px] font-bold border"
              :class="
                summary.coveredScores.has(lvl)
                  ? 'border-[var(--color-accent)] bg-[var(--color-accent-soft)] text-[var(--color-accent)]'
                  : 'border-[var(--color-border)] bg-[var(--color-surface)] text-[var(--color-text-muted)] opacity-50'
              "
            >
              RS{{ lvl }}
            </div>
          </div>
          <div class="flex items-center justify-between text-[10px] text-[var(--color-text-muted)]">
            <span>{{ t('pvd.rs1Label') }}</span>
            <span>{{ t('pvd.rs4Label') }}</span>
            <span>{{ t('pvd.rs8Label') }}</span>
          </div>
          <div v-if="summary.riskTiers.length > 0" class="space-y-1 border-t border-[var(--color-border)] pt-2.5 text-xs">
            <div v-for="tier in summary.riskTiers" :key="`tier-${tier.score}`" class="flex items-center justify-between">
              <div class="flex items-center gap-2">
                <span class="font-mono font-semibold text-[var(--color-text-primary)]">RS{{ tier.score }}</span>
                <span class="text-[var(--color-text-secondary)]">{{ tier.label }}</span>
                <span class="text-[11px] text-[var(--color-text-muted)]">({{ tier.count }} {{ tier.count === 1 ? t('pvd.policyLower') : t('pvd.policiesLower') }})</span>
              </div>
              <span class="font-mono text-[var(--color-text-primary)]">{{ tier.weightPct.toFixed(1) }}%</span>
            </div>
          </div>
          <div v-else class="text-xs text-[var(--color-text-muted)]">
            {{ t('pvd.noRiskMeta') }}
          </div>
        </div>
      </UiAppCard>
    </div>

    <!-- Search & Sort Controls -->
    <div class="flex flex-wrap items-center justify-between gap-3">
      <div class="relative w-full sm:w-72">
        <input
          id="pvd-search-input"
          v-model="searchQuery"
          type="search"
          :placeholder="t('pvd.searchPlaceholder')"
          class="h-9 w-full rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-component-input)] px-3 pr-8 text-sm text-[var(--color-text-primary)]"
        />
        <button
          v-if="searchQuery"
          type="button"
          class="pvd-search-clear absolute right-2 top-2 text-xs text-[var(--color-text-muted)]"
          @click="searchQuery = ''"
        >
          ✕
        </button>
      </div>
      <div class="flex flex-wrap items-center gap-1.5">
        <button
          v-for="[key, labelKey] in sortOptions"
          :id="`pvd-sort-${key}`"
          :key="key"
          type="button"
          :data-sort-dir="sortBy === key ? sortDir : undefined"
          class="pvd-sort-btn sort-pill rounded-[var(--radius-sm)] border px-2.5 py-1 text-xs font-medium transition-colors"
          :class="
            sortBy === key
              ? 'active sort-pill-active border-[var(--color-accent)] bg-[var(--color-accent-soft)] text-[var(--color-accent)]'
              : 'border-[var(--color-border)] bg-[var(--color-surface-raised)] text-[var(--color-text-secondary)]'
          "
          @click="setSort(key)"
        >
          {{ t(labelKey) }}
        </button>
      </div>
    </div>

    <!-- Policy Cards Grouped by AMC -->
    <div id="pvd-policies-section" class="space-y-4">
      <div class="flex items-center justify-between">
        <h4 class="text-sm font-bold text-[var(--color-text-primary)]">{{ t('pvd.subPolicyHeading') }}</h4>
        <span class="rounded-full border border-[var(--color-border)] bg-[var(--color-surface)] px-2.5 py-0.5 font-mono text-xs text-[var(--color-text-muted)]">
          {{ filteredPolicies.length }} / {{ policies.length }}
        </span>
      </div>

      <div v-if="amcGroups.length === 0" class="rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-surface-raised)] p-6 text-center space-y-2">
        <div class="text-sm text-[var(--color-text-muted)]">{{ t('pvd.noMatchPolicy', { query: searchQuery }) }}</div>
        <UiAppButton v-if="searchQuery || selectedSlice" size="xs" @click="searchQuery = ''; selectedSlice = null;">
          {{ t('pvd.clearFilter') }}
        </UiAppButton>
      </div>

      <section
        v-for="group in amcGroups"
        :key="group.amcKey"
        :data-amc-key="group.amcKey"
        class="pvd-amc-group rounded-[var(--radius-lg)] border border-[var(--color-border)] bg-[var(--color-surface-raised)] p-4 space-y-3"
      >
        <div class="pvd-amc-group-header grid grid-cols-1 gap-3 border-b border-[var(--color-border)] pb-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center">
          <div class="flex min-w-0 items-center gap-3">
            <SymbolIcon :symbol="group.iconSymbol" asset-type="provident-fund" :size="32" :fund-name="group.iconFundName" />
            <div class="min-w-0 flex-1 space-y-1">
              <div class="flex flex-wrap items-center gap-1.5">
                <h5 class="truncate text-sm font-bold text-[var(--color-text-primary)]" :title="group.amcLabel">{{ group.amcLabel }}</h5>
                <UiAppBadge v-if="group.amcAbbr" tone="info">{{ group.amcAbbr }}</UiAppBadge>
                <UiAppBadge tone="neutral">{{ t('pvd.policiesCount', { count: group.policies.length }) }}</UiAppBadge>
                <UiAppBadge tone="neutral">{{ t('pvd.amcShare', { pct: group.weightPct.toFixed(1) }) }}</UiAppBadge>
              </div>
              <div v-if="group.masterFunds.length > 0" class="truncate text-xs text-[var(--color-text-muted)]" :title="group.masterFunds.join(' · ')">
                {{ group.masterFunds.join(' · ') }}
              </div>
            </div>
          </div>

          <div class="flex items-center justify-between gap-3 sm:justify-end">
            <div class="text-left font-mono tabular-nums sm:text-right">
              <div class="privacy-mask text-sm font-bold text-[var(--color-text-primary)]">
                {{ formatMoney(group.totalValue, currency) }}
              </div>
              <div class="text-[11px] font-semibold" :class="group.earnings >= 0 ? 'pl-positive' : 'pl-negative'">
                {{ formatSignedMoney(group.earnings, currency) }} ({{ formatPercent(group.returnPct) }})
              </div>
            </div>
            <button
              type="button"
              class="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-surface)] text-[var(--color-text-secondary)] transition-colors hover:border-[var(--color-accent)] hover:text-[var(--color-accent)]"
              :title="collapsedGroups[group.amcKey] ? t('pvd.expandGroup') : t('pvd.collapseGroup')"
              :aria-label="collapsedGroups[group.amcKey] ? t('pvd.expandGroup') : t('pvd.collapseGroup')"
              :aria-expanded="!collapsedGroups[group.amcKey]"
              @click="toggleGroup(group.amcKey)"
            >
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="2"
                stroke-linecap="round"
                stroke-linejoin="round"
                class="h-3.5 w-3.5 transition-transform duration-150"
                :class="collapsedGroups[group.amcKey] ? '-rotate-90' : 'rotate-0'"
                aria-hidden="true"
              >
                <polyline points="6 9 12 15 18 9" />
              </svg>
            </button>
          </div>
        </div>

        <div v-if="!collapsedGroups[group.amcKey]" class="space-y-3">
          <div class="grid grid-cols-2 gap-2.5 rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-surface)] p-2.5 sm:grid-cols-4">
            <div class="min-w-0">
              <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.principalCost') }}</div>
              <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">{{ formatMoney(group.principal, currency) }}</div>
            </div>
            <div class="min-w-0">
              <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.totalEarnings') }}</div>
              <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold" :class="group.earnings >= 0 ? 'pl-positive' : 'pl-negative'">{{ formatSignedMoney(group.earnings, currency) }}</div>
            </div>
            <div class="min-w-0">
              <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.empPoolTitle') }}</div>
              <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">{{ formatMoney(group.empTotal, currency) }}</div>
            </div>
            <div class="min-w-0">
              <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.emprPoolTitle') }}</div>
              <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">{{ formatMoney(group.emrTotal, currency) }}</div>
            </div>
          </div>

          <div
            v-for="pol in group.policies"
            :id="`pvd-policy-${pol.domIdSuffix}`"
            :key="pol.uniqueKey"
            :data-symbol="pol.symbol"
            :data-amc="pol.amcKey"
            class="pvd-policy-card rounded-[var(--radius-md)] border border-[var(--color-border)] bg-[var(--color-surface)] p-4 space-y-3"
          >
            <div class="grid grid-cols-1 gap-3 md:grid-cols-[minmax(0,1fr)_auto] md:items-center">
              <div class="flex min-w-0 items-start gap-3">
                <SymbolIcon :symbol="pol.symbol" asset-type="provident-fund" :size="36" :fund-name="pol.pvdFundName" class="mt-0.5" />
                <div class="min-w-0 flex-1 space-y-1.5">
                  <div class="flex min-w-0 items-center gap-2">
                    <span
                      class="shrink-0 rounded border px-2 py-0.5 font-mono text-xs font-bold"
                      :style="{
                        backgroundColor: `${pol.color}18`,
                        color: pol.color,
                        borderColor: `${pol.color}30`,
                      }"
                    >
                      {{ pol.displaySymbol }}
                    </span>
                    <div class="pvd-policy-name min-w-0 truncate text-sm font-semibold text-[var(--color-text-primary)]" :title="pol.name">
                      {{ pol.name }}
                    </div>
                    <button
                      :id="`btn-pvd-factsheet-${pol.domIdSuffix}`"
                      type="button"
                      class="factsheet-icon-btn inline-flex h-6 w-6 shrink-0 items-center justify-center rounded border border-[var(--color-border)] bg-[var(--color-surface-raised)] text-[var(--color-text-secondary)] transition-colors hover:border-[var(--color-accent)] hover:text-[var(--color-accent)]"
                      :title="t('factsheet.viewBtn')"
                      :aria-label="t('factsheet.viewBtn')"
                      @click="emit('openFactsheet', pol.symbol, 'provident-fund', pol.pvdFundName, pol.name, pol.nameTh)"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" class="h-3.5 w-3.5" aria-hidden="true">
                        <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                        <polyline points="14 2 14 8 20 8" />
                        <line x1="16" y1="13" x2="8" y2="13" />
                        <line x1="16" y1="17" x2="8" y2="17" />
                      </svg>
                    </button>
                  </div>
                  <div class="flex flex-wrap items-center gap-1.5">
                    <UiAppBadge tone="neutral">{{ t('pvd.weightPctLabel', { pct: pol.weightPct.toFixed(1) }) }}</UiAppBadge>
                    <UiAppBadge :tone="pol.risk.tier === 'high' || pol.risk.tier === 'very-high' ? 'negative' : pol.risk.tier === 'moderate' ? 'warning' : 'positive'">
                      {{ pol.risk.code }} · {{ pol.risk.label }}
                    </UiAppBadge>
                    <UiAppBadge v-if="pol.aimcType" :title="pol.aimcDescription || pol.aimcType">AIMC: {{ pol.aimcType }}</UiAppBadge>
                    <span v-if="pol.pvdFundName && pol.pvdFundName !== group.amcLabel" class="truncate text-[11px] text-[var(--color-text-muted)]" :title="pol.pvdFundName">
                      {{ pol.pvdFundName }}
                    </span>
                  </div>
                </div>
              </div>

              <div class="flex flex-row items-baseline justify-between gap-2 border-t border-[var(--color-border)] pt-2 font-mono tabular-nums md:flex-col md:items-end md:justify-center md:border-t-0 md:pt-0 md:text-right">
                <div class="privacy-mask text-base font-bold text-[var(--color-text-primary)]">{{ formatMoney(pol.holdingValue, currency) }}</div>
                <div class="flex items-center gap-2 md:flex-col md:items-end md:gap-0.5">
                  <SecondaryCurrency :amount="pol.holdingValue" :exchange-rate="exchangeRate" :has-rate="hasRate" variant="compact" />
                  <div class="text-xs font-semibold" :class="pol.returnPct >= 0 ? 'pl-positive' : 'pl-negative'">
                    {{ formatSignedMoney(pol.earnings, currency) }} ({{ formatPercent(pol.returnPct) }})
                  </div>
                </div>
              </div>
            </div>

            <div class="grid grid-cols-2 gap-2 border-t border-[var(--color-border)] pt-3 sm:grid-cols-4">
              <div class="min-w-0 rounded-[var(--radius-sm)] border border-[var(--color-border)]/70 bg-[var(--color-surface-raised)]/60 px-2.5 py-2">
                <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('summary.totalUnits') }}</div>
                <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">
                  {{ pol.totalShares.toLocaleString(undefined, { maximumFractionDigits: getQtyDigits(pol.symbol) }) }}
                </div>
              </div>
              <div class="min-w-0 rounded-[var(--radius-sm)] border border-[var(--color-border)]/70 bg-[var(--color-surface-raised)]/60 px-2.5 py-2">
                <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.currentNav') }}</div>
                <div class="mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">
                  {{ pol.currentPrice.toFixed(getPriceDigits(pol.symbol)) }}
                </div>
              </div>
              <div class="min-w-0 rounded-[var(--radius-sm)] border border-[var(--color-border)]/70 bg-[var(--color-surface-raised)]/60 px-2.5 py-2">
                <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.principalCost') }}</div>
                <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">
                  {{ formatMoney(pol.principal, currency) }}
                </div>
              </div>
              <div class="min-w-0 rounded-[var(--radius-sm)] border border-[var(--color-border)]/70 bg-[var(--color-surface-raised)]/60 px-2.5 py-2">
                <div class="truncate text-[10px] uppercase tracking-wide text-[var(--color-text-muted)]">{{ t('pvd.avgUnitCost') }}</div>
                <div class="mt-0.5 font-mono tabular-nums text-xs font-semibold text-[var(--color-text-primary)]">
                  {{ pol.averageCost.toFixed(getPriceDigits(pol.symbol)) }}
                </div>
              </div>
            </div>

            <div class="grid grid-cols-1 gap-2.5 sm:grid-cols-2 text-xs">
              <div class="pvd-pool-box emp rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-surface-raised)] p-3 space-y-2">
                <div class="flex items-center justify-between gap-2 font-semibold text-[var(--color-text-primary)]">
                  <span class="flex items-center gap-1.5 truncate">
                    <span class="h-2 w-2 shrink-0 rounded-full bg-sky-500" />
                    <span class="truncate">{{ t('pvd.empPoolTitle') }}</span>
                  </span>
                  <span class="privacy-mask shrink-0 font-mono tabular-nums">{{ formatMoney(pol.employeeTotal, currency) }}</span>
                </div>
                <div class="grid grid-cols-3 items-end gap-2 border-t border-[var(--color-border)]/60 pt-2">
                  <div class="min-w-0">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.empContribPrincipal')">{{ t('pvd.empContribPrincipal') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium text-[var(--color-text-primary)]">{{ formatMoney(pol.employeePrincipal, currency) }}</div>
                  </div>
                  <div class="min-w-0">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.empContribEarnings')">{{ t('pvd.empContribEarnings') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium" :class="pol.employeeEarnings >= 0 ? 'pl-positive' : 'pl-negative'">
                      {{ formatSignedMoney(pol.employeeEarnings, currency) }}
                    </div>
                  </div>
                  <div class="min-w-0 text-right">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.unitsLabel')">{{ t('pvd.unitsLabel') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium text-[var(--color-text-primary)]">{{ pol.employeeShares.toLocaleString(undefined, { maximumFractionDigits: getQtyDigits(pol.symbol) }) }}</div>
                  </div>
                </div>
              </div>

              <div class="pvd-pool-box empr rounded-[var(--radius-sm)] border border-[var(--color-border)] bg-[var(--color-surface-raised)] p-3 space-y-2">
                <div class="flex items-center justify-between gap-2 font-semibold text-[var(--color-text-primary)]">
                  <span class="flex items-center gap-1.5 truncate">
                    <span class="h-2 w-2 shrink-0 rounded-full bg-amber-500" />
                    <span class="truncate">{{ t('pvd.emprPoolTitle') }}</span>
                  </span>
                  <span class="privacy-mask shrink-0 font-mono tabular-nums">{{ formatMoney(pol.employerTotal, currency) }}</span>
                </div>
                <div class="grid grid-cols-3 items-end gap-2 border-t border-[var(--color-border)]/60 pt-2">
                  <div class="min-w-0">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.emprMatchPrincipal')">{{ t('pvd.emprMatchPrincipal') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium text-[var(--color-text-primary)]">{{ formatMoney(pol.employerPrincipal, currency) }}</div>
                  </div>
                  <div class="min-w-0">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.emprMatchEarnings')">{{ t('pvd.emprMatchEarnings') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium" :class="pol.employerEarnings >= 0 ? 'pl-positive' : 'pl-negative'">
                      {{ formatSignedMoney(pol.employerEarnings, currency) }}
                    </div>
                  </div>
                  <div class="min-w-0 text-right">
                    <div class="truncate text-[10px] text-[var(--color-text-muted)]" :title="t('pvd.unitsLabel')">{{ t('pvd.unitsLabel') }}</div>
                    <div class="privacy-mask mt-0.5 font-mono tabular-nums text-xs font-medium text-[var(--color-text-primary)]">{{ pol.employerShares.toLocaleString(undefined, { maximumFractionDigits: getQtyDigits(pol.symbol) }) }}</div>
                  </div>
                </div>
              </div>
            </div>

            <div v-if="pol.objective" class="border-t border-[var(--color-border)] pt-2 text-xs text-[var(--color-text-secondary)]">
              <span class="font-semibold text-[var(--color-text-primary)]">{{ t('pvd.secObjective') }}</span> {{ pol.objective }}
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
