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
                ForEach(positions) { pos in
                    pvdPositionCard(pos)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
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
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(pos.displaySymbol)
                        .font(.headline.bold())
                        .foregroundStyle(theme.textPrimary)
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

            HStack {
                Text("Units: \(SgskFormatters.formatShares(pos.totalShares, assetType: pos.assetType))")
                    .font(.caption2.monospacedDigit())
                    .foregroundStyle(theme.textMuted)
                Spacer()
                Text("NAV: \(SgskFormatters.formatMoney(pos.currentPrice, currency: currency, privacy: privacy, fractionDigits: 4))")
                    .font(.caption2.monospacedDigit())
                    .foregroundStyle(theme.textMuted)
            }

            HStack(spacing: 12) {
                if let emp = pos.employeeContribution {
                    Label("Emp: \(SgskFormatters.formatMoney(emp, currency: currency, privacy: privacy))", systemImage: "person")
                        .font(.caption2.monospacedDigit())
                        .foregroundStyle(theme.textSecondary)
                }
                if let empr = pos.employerMatching {
                    Label("Co: \(SgskFormatters.formatMoney(empr, currency: currency, privacy: privacy))", systemImage: "building.2")
                        .font(.caption2.monospacedDigit())
                        .foregroundStyle(theme.textSecondary)
                }
                Spacer()
                Button {
                    onSelectFactsheet(pos)
                } label: {
                    Label("Factsheet", systemImage: "doc.text")
                        .font(.caption.weight(.semibold))
                }
                .buttonStyle(.bordered)
                .controlSize(.mini)
                .tint(theme.assetProvidentFund)
            }
        }
        .sgskCard()
    }
}
