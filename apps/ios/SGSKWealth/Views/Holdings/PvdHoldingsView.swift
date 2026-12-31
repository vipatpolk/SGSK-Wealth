import SwiftUI

struct PvdHoldingsView: View {
    @Environment(\.sgskTheme) private var theme
    let positions: [PortfolioPosition]
    let currency: AppCurrency
    let privacy: Bool
    let lang: AppLanguage
    let onSelectFactsheet: (PortfolioPosition) -> Void

    private var totalValue: Double { positions.reduce(0) { $0 + $1.holdingValue } }
    private var totalEmpContrib: Double { positions.reduce(0) { $0 + ($1.employeeContribution ?? 0) } }
    private var totalEmpEarnings: Double { positions.reduce(0) { $0 + ($1.employeeEarnings ?? 0) } }
    private var totalEmprMatch: Double { positions.reduce(0) { $0 + ($1.employerMatching ?? 0) } }
    private var totalEmprEarnings: Double { positions.reduce(0) { $0 + ($1.employerEarnings ?? 0) } }

    private struct AmcGroup: Identifiable {
        let id: String
        let label: String
        let abbr: String?
        let masterFunds: [String]
        let totalValue: Double
        let totalCost: Double
        let weightPct: Double
        let positions: [PortfolioPosition]

        var earnings: Double { totalValue - totalCost }
        var returnPct: Double { totalCost > 0 ? (earnings / totalCost) * 100 : 0 }
    }

    private var amcGroups: [AmcGroup] {
        let grouped = Dictionary(grouping: positions) { pos -> String in
            let raw = pos.pvdAmcId ?? pos.pvdAmcName ?? pos.pvdFundName ?? ""
            let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? "unassigned" : trimmed
        }
        let overallTotal = totalValue
        return grouped.map { key, items in
            let first = items[0]
            let labelRaw = lang == .th
                ? (first.pvdAmcNameTh ?? first.pvdAmcName ?? first.pvdFundName)
                : (first.pvdAmcName ?? first.pvdAmcNameTh ?? first.pvdFundName)
            let label = (labelRaw?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty == false)
                ? labelRaw!.trimmingCharacters(in: .whitespacesAndNewlines)
                : String(localized: "pvd.unassignedAmc", defaultValue: "Other / Unassigned AMC")
            let groupVal = items.reduce(0) { $0 + $1.holdingValue }
            let groupCost = items.reduce(0) { $0 + $1.totalCost }
            let weight = overallTotal > 0 ? (groupVal / overallTotal) * 100 : 0
            let masterFunds = Array(Set(items.compactMap { $0.pvdFundName?.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty })).sorted()
            return AmcGroup(
                id: key,
                label: label,
                abbr: first.pvdAmcAbbr?.trimmingCharacters(in: .whitespacesAndNewlines),
                masterFunds: masterFunds,
                totalValue: groupVal,
                totalCost: groupCost,
                weightPct: weight,
                positions: items.sorted { $0.holdingValue > $1.holdingValue }
            )
        }
        .sorted { $0.totalValue > $1.totalValue }
    }

    var body: some View {
        if positions.isEmpty {
            ContentUnavailableView(
                "No Provident Fund Holdings",
                systemImage: "building.columns",
                description: Text("Provident fund policies and employee/employer contributions will appear here.")
            )
            .padding(.top, 40)
        } else {
            LazyVStack(spacing: 12) {
                summaryCard
                ForEach(amcGroups) { group in
                    amcGroupHeader(group)
                    ForEach(group.positions) { pos in
                        pvdPositionCard(pos)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
    }

    private func amcGroupHeader(_ group: AmcGroup) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(group.label)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(theme.textPrimary)
                        if let abbr = group.abbr, !abbr.isEmpty {
                            Text(abbr)
                                .font(.caption2.weight(.semibold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(theme.assetProvidentFund.opacity(0.16))
                                .foregroundStyle(theme.assetProvidentFund)
                                .clipShape(Capsule())
                        }
                    }
                    if !group.masterFunds.isEmpty {
                        Text(group.masterFunds.joined(separator: " · "))
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                            .lineLimit(1)
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(SgskFormatters.formatMoney(group.totalValue, currency: currency, privacy: privacy))
                        .font(.subheadline.weight(.bold).monospacedDigit())
                        .foregroundStyle(theme.textPrimary)
                    Text("\(String(format: "%.1f%%", group.weightPct)) · \(SgskFormatters.formatPercent(group.returnPct))")
                        .font(.caption2.weight(.semibold).monospacedDigit())
                        .foregroundStyle(SgskFormatters.plColor(group.earnings, theme: theme))
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(theme.surfaceOverlay.opacity(0.6))
        .clipShape(RoundedRectangle(cornerRadius: 10))
    }

    private var summaryCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Label("Provident Fund Summary", systemImage: "building.columns.fill")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.assetProvidentFund)
                Spacer()
                Text(SgskFormatters.formatMoney(totalValue, currency: currency, privacy: privacy))
                    .font(.headline.bold().monospacedDigit())
                    .foregroundStyle(theme.textPrimary)
            }

            Divider().overlay(theme.borderSubtle)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                breakdownMetric("Employee Contribution", totalEmpContrib)
                breakdownMetric("Employee Earnings", totalEmpEarnings, color: SgskFormatters.plColor(totalEmpEarnings, theme: theme))
                breakdownMetric("Employer Matching", totalEmprMatch)
                breakdownMetric("Employer Earnings", totalEmprEarnings, color: SgskFormatters.plColor(totalEmprEarnings, theme: theme))
            }
        }
        .sgskCard()
    }

    private func breakdownMetric(_ label: String, _ value: Double, color: Color? = nil) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption2)
                .foregroundStyle(theme.textMuted)
            Text(SgskFormatters.formatMoney(value, currency: currency, privacy: privacy))
                .font(.subheadline.weight(.semibold).monospacedDigit())
                .foregroundStyle(color ?? theme.textPrimary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func pvdPositionCard(_ pos: PortfolioPosition) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Text(pos.displaySymbol)
                            .font(.headline.bold())
                            .foregroundStyle(theme.textPrimary)
                        Button {
                            onSelectFactsheet(pos)
                        } label: {
                            Image(systemName: "doc.text")
                                .font(.caption.weight(.semibold))
                        }
                        .buttonStyle(.bordered)
                        .controlSize(.mini)
                        .tint(theme.assetProvidentFund)
                        .accessibilityLabel("Factsheet")
                    }
                    Text(pos.pvdFundName ?? pos.policyName ?? pos.name)
                        .font(.caption)
                        .foregroundStyle(theme.textSecondary)
                        .lineLimit(2)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(SgskFormatters.formatMoney(pos.holdingValue, currency: currency, privacy: privacy))
                        .font(.subheadline.weight(.bold).monospacedDigit())
                        .foregroundStyle(theme.textPrimary)
                    Text(SgskFormatters.formatPercent(pos.unrealizedPLPercent))
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(SgskFormatters.plColor(pos.unrealizedPL, theme: theme))
                }
            }

            Divider().overlay(theme.borderSubtle)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Units")
                        .font(.caption2)
                        .foregroundStyle(theme.textMuted)
                    Text(SgskFormatters.formatShares(pos.totalShares, assetType: pos.assetType))
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(theme.textPrimary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                VStack(alignment: .trailing, spacing: 2) {
                    Text("NAV")
                        .font(.caption2)
                        .foregroundStyle(theme.textMuted)
                    Text(SgskFormatters.formatMoney(pos.currentPrice, currency: currency, privacy: privacy, fractionDigits: 4))
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(theme.textPrimary)
                }
                .frame(maxWidth: .infinity, alignment: .trailing)

                if let emp = pos.employeeContribution {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Employee")
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                        Text(SgskFormatters.formatMoney(emp, currency: currency, privacy: privacy))
                            .font(.caption.weight(.medium).monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }

                if let empr = pos.employerMatching {
                    VStack(alignment: .trailing, spacing: 2) {
                        Text("Employer")
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                        Text(SgskFormatters.formatMoney(empr, currency: currency, privacy: privacy))
                            .font(.caption.weight(.medium).monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .trailing)
                }
            }
        }
        .sgskCard()
    }
}
