import Charts
import SwiftUI

enum ToolSegment: String, CaseIterable {
    case avgCost = "Avg Cost"
    case tvm = "TVM"
    case rebalance = "Rebalance"
}

struct ToolsView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore

    @State private var selectedTool: ToolSegment = .avgCost

    // Avg Cost State
    @State private var avgCurrentShares = "100"
    @State private var avgCurrentPrice = "150"
    @State private var avgMarketPrice = "130"
    @State private var avgBuyShares = "50"
    @State private var avgBuyPrice = "125"
    @State private var avgFeePct = "0.15"

    // TVM State
    @State private var tvmMode: TvmSolveMode = .fv
    @State private var tvmPv = "100000"
    @State private var tvmPmt = "10000"
    @State private var tvmRate = "8"
    @State private var tvmYears = "15"
    @State private var tvmTargetFv = "5000000"
    @State private var tvmCompounding: CompoundingFrequency = .monthly

    // Rebalance State
    @State private var rebalanceMode: RebalanceMode = .standard
    @State private var customCashDeposit = "50000"
    @State private var customTargets: [String: Double] = [:]

    private var holdings: PortfolioHoldingsResponse {
        portfolioStore.activeHoldings(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    var body: some View {
        ZStack {
            theme.surface.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 14) {
                    Picker("Tool", selection: $selectedTool) {
                        ForEach(ToolSegment.allCases, id: \.self) { t in
                            Text(t.rawValue).tag(t)
                        }
                    }
                    .pickerStyle(.segmented)

                    switch selectedTool {
                    case .avgCost: avgCostSection
                    case .tvm: tvmSection
                    case .rebalance: rebalanceSection
                    }
                }
                .padding(16)
            }
        }
        .navigationTitle("Financial Tools")
        .accessibilityIdentifier("tools-view")
    }

    // MARK: - Avg Cost Simulator

    private var avgCostSection: some View {
        let curShares = Double(avgCurrentShares) ?? 0
        let curAvg = Double(avgCurrentPrice) ?? 0
        let mktPrice = Double(avgMarketPrice) ?? curAvg
        let buyShares = Double(avgBuyShares) ?? 0
        let buyPrice = Double(avgBuyPrice) ?? 0
        let feePct = Double(avgFeePct) ?? 0

        let snapshot = PositionSnapshot(totalShares: curShares, totalCost: curShares * curAvg, averageCost: curAvg, currentPrice: mktPrice)
        let sim = SgskCalculators.simulateAvgCost(
            initial: snapshot,
            steps: [SimulatedTradeStep(action: .buy, shares: buyShares, price: buyPrice, feePercent: feePct)]
        )
        let curr = settingsStore.currency

        return VStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 10) {
                Text("Current Position & Planned Trade")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)

                numericRow("Current Shares", text: $avgCurrentShares)
                numericRow("Current Avg Cost", text: $avgCurrentPrice)
                numericRow("Market Price", text: $avgMarketPrice)
                Divider().overlay(theme.borderSubtle)
                numericRow("Additional Buy Shares", text: $avgBuyShares)
                numericRow("Buy Price", text: $avgBuyPrice)
                numericRow("Fee (%)", text: $avgFeePct)
            }
            .sgskCard()

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                KpiCardView(
                    title: "New Avg Cost",
                    value: SgskFormatters.formatMoney(sim.averageCost, currency: curr),
                    subtitle: SgskFormatters.formatPercent(sim.deltaAverageCostPercent),
                    valueColor: theme.primary
                )
                KpiCardView(
                    title: "New Total Shares",
                    value: SgskFormatters.formatShares(sim.totalShares),
                    subtitle: "Outlay \(SgskFormatters.formatMoney(sim.totalOutlay, currency: curr))"
                )
                KpiCardView(
                    title: "Simulated Value",
                    value: SgskFormatters.formatMoney(sim.holdingValue, currency: curr)
                )
                KpiCardView(
                    title: "Unrealized P&L",
                    value: SgskFormatters.formatSignedMoney(sim.unrealizedPL, currency: curr),
                    subtitle: SgskFormatters.formatPercent(sim.unrealizedPLPercent),
                    valueColor: SgskFormatters.plColor(sim.unrealizedPL, theme: theme)
                )
            }
        }
    }

    // MARK: - TVM Calculator

    private var tvmSection: some View {
        let result = SgskCalculators.calculateTVM(
            mode: tvmMode,
            presentValue: Double(tvmPv) ?? 0,
            payment: Double(tvmPmt) ?? 0,
            annualRatePct: Double(tvmRate) ?? 0,
            years: Double(tvmYears) ?? 0,
            targetFutureValue: Double(tvmTargetFv) ?? 0,
            compounding: tvmCompounding
        )
        let curr = settingsStore.currency

        return VStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 10) {
                Picker("Solve For", selection: $tvmMode) {
                    ForEach(TvmSolveMode.allCases) { m in
                        Text(m.rawValue).tag(m)
                    }
                }
                .pickerStyle(.segmented)

                if tvmMode != .pv { numericRow("Present Value (PV)", text: $tvmPv) }
                if tvmMode != .pmt { numericRow("Periodic Payment (PMT)", text: $tvmPmt) }
                if tvmMode != .rate { numericRow("Annual Rate (%)", text: $tvmRate) }
                if tvmMode != .n { numericRow("Years (N)", text: $tvmYears) }
                if tvmMode != .fv { numericRow("Target Future Value (FV)", text: $tvmTargetFv) }

                HStack {
                    Text("Compounding")
                        .font(.caption)
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    Picker("Compounding", selection: $tvmCompounding) {
                        ForEach(CompoundingFrequency.allCases) { freq in
                            Text(freq.label).tag(freq)
                        }
                    }
                    .pickerStyle(.menu)
                }
            }
            .sgskCard()

            if let err = result.errorMessage, !result.isValid {
                Text(err)
                    .font(.caption)
                    .foregroundStyle(theme.plNegative)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .sgskCard()
            } else {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                    KpiCardView(
                        title: "Future Value",
                        value: SgskFormatters.formatMoney(result.futureValue, currency: curr),
                        subtitle: "\(String(format: "%.2fx", result.multiplier)) growth",
                        valueColor: theme.plPositive
                    )
                    KpiCardView(
                        title: "Total Interest",
                        value: SgskFormatters.formatMoney(result.totalInterestEarned, currency: curr),
                        subtitle: "EAR \(SgskFormatters.formatPercent(result.effectiveAnnualRatePct, signed: false))"
                    )
                    KpiCardView(
                        title: "Total Invested",
                        value: SgskFormatters.formatMoney(result.totalInvested, currency: curr)
                    )
                    KpiCardView(
                        title: tvmMode == .n ? "Years Required" : (tvmMode == .rate ? "Required Rate" : "Monthly PMT"),
                        value: tvmMode == .n
                            ? "\(String(format: "%.1f yrs", result.years))"
                            : (tvmMode == .rate ? SgskFormatters.formatPercent(result.annualRatePct, signed: false) : SgskFormatters.formatMoney(result.payment, currency: curr)),
                        valueColor: theme.primary
                    )
                }

                if !result.schedule.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Compounding Growth Curve")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(theme.textPrimary)
                        Chart(result.schedule) { entry in
                            AreaMark(
                                x: .value("Year", entry.year),
                                y: .value("Balance", entry.endBalance)
                            )
                            .foregroundStyle(theme.primary.opacity(0.25))
                            LineMark(
                                x: .value("Year", entry.year),
                                y: .value("Balance", entry.endBalance)
                            )
                            .foregroundStyle(theme.primary)
                        }
                        .frame(height: 180)
                    }
                    .sgskCard()
                }
            }
        }
    }

    // MARK: - Rebalance Planner

    private var rebalanceSection: some View {
        let open = holdings.openPositions
        let equalPct = open.isEmpty ? 0 : (100.0 / Double(open.count))
        let inputs = open.map { pos in
            RebalanceInputPosition(
                symbol: pos.symbol,
                displaySymbol: pos.displaySymbol,
                currentValue: pos.holdingValue,
                currentPrice: pos.currentPrice,
                targetPercent: customTargets[pos.symbol] ?? equalPct
            )
        }
        let plan = SgskCalculators.calculateRebalance(
            positions: inputs,
            mode: rebalanceMode,
            customCashDeposit: Double(customCashDeposit) ?? 0
        )
        let curr = settingsStore.currency

        return VStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 10) {
                Picker("Mode", selection: $rebalanceMode) {
                    Text("Standard").tag(RebalanceMode.standard)
                    Text("No-Sell Min").tag(RebalanceMode.noSellMinInflow)
                    Text("Cash Deposit").tag(RebalanceMode.noSellCashDeposit)
                }
                .pickerStyle(.segmented)

                if rebalanceMode == .noSellCashDeposit {
                    numericRow("Cash Deposit (\(curr.rawValue))", text: $customCashDeposit)
                }

                HStack {
                    Button("Equal Weight") {
                        for p in open { customTargets[p.symbol] = equalPct }
                    }
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    Spacer()
                    Text("Target Portfolio: \(SgskFormatters.formatMoney(plan.totalTargetValue, currency: curr))")
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(theme.textSecondary)
                }
            }
            .sgskCard()

            if open.isEmpty {
                ContentUnavailableView("No Open Positions", systemImage: "scale.3d", description: Text("Add holdings to generate a rebalance plan."))
            } else {
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                    KpiCardView(title: "Total Buy", value: SgskFormatters.formatMoney(plan.totalBuyAmount, currency: curr), valueColor: theme.plPositive)
                    KpiCardView(title: "Total Sell", value: SgskFormatters.formatMoney(plan.totalSellAmount, currency: curr), valueColor: theme.plNegative)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("Recommended Orders")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(theme.textPrimary)

                    ForEach(plan.orders) { order in
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text(order.action)
                                        .font(.caption2.weight(.bold))
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(order.action == "BUY" ? theme.plPositiveSoft : (order.action == "SELL" ? theme.plNegativeSoft : theme.surfaceOverlay))
                                        .foregroundStyle(order.action == "BUY" ? theme.plPositive : (order.action == "SELL" ? theme.plNegative : theme.textMuted))
                                        .clipShape(Capsule())
                                    Text(order.displaySymbol)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(theme.textPrimary)
                                }
                                Text("\(SgskFormatters.formatPercent(order.currentPercent, signed: false, fractionDigits: 1)) → \(SgskFormatters.formatPercent(order.targetPercent, signed: false, fractionDigits: 1))")
                                    .font(.caption2.monospacedDigit())
                                    .foregroundStyle(theme.textMuted)
                            }
                            Spacer()
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(SgskFormatters.formatSignedMoney(order.deltaValue, currency: curr))
                                    .font(.subheadline.weight(.semibold).monospacedDigit())
                                    .foregroundStyle(SgskFormatters.plColor(order.deltaValue, theme: theme))
                                Text("\(SgskFormatters.formatShares(abs(order.deltaShares))) sh")
                                    .font(.caption2.monospacedDigit())
                                    .foregroundStyle(theme.textSecondary)
                            }
                        }
                        if order.id != plan.orders.last?.id { Divider().overlay(theme.borderSubtle) }
                    }
                }
                .sgskCard()
            }
        }
    }

    private func numericRow(_ title: String, text: Binding<String>) -> some View {
        HStack {
            Text(title)
                .font(.caption)
                .foregroundStyle(theme.textSecondary)
            Spacer()
            TextField("0", text: text)
                .keyboardType(.decimalPad)
                .multilineTextAlignment(.trailing)
                .font(.subheadline.monospacedDigit())
                .foregroundStyle(theme.textPrimary)
                .frame(width: 120)
                .padding(.horizontal, 8)
                .padding(.vertical, 6)
                .background(theme.surfaceOverlay.opacity(0.6))
                .clipShape(RoundedRectangle(cornerRadius: 8))
        }
    }
}
