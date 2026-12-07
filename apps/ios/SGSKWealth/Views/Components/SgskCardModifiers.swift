import SwiftUI

struct SgskCardStyle: ViewModifier {
    @Environment(\.sgskTheme) private var theme
    var cornerRadius: CGFloat = 14
    var padding: CGFloat = 14

    func body(content: Content) -> some View {
        content
            .padding(padding)
            .background(theme.surfaceRaised)
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(theme.border, lineWidth: 1)
            )
    }
}

extension View {
    func sgskCard(cornerRadius: CGFloat = 14, padding: CGFloat = 14) -> some View {
        modifier(SgskCardStyle(cornerRadius: cornerRadius, padding: padding))
    }
}

struct KpiCardView: View {
    @Environment(\.sgskTheme) private var theme
    let title: String
    let value: String
    var subtitle: String? = nil
    var valueColor: Color? = nil
    var subtitleColor: Color? = nil
    var accessibilityId: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.caption.weight(.medium))
                .foregroundStyle(theme.textMuted)
                .lineLimit(1)

            Text(value)
                .font(.headline.weight(.bold).monospacedDigit())
                .foregroundStyle(valueColor ?? theme.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)

            if let subtitle, !subtitle.isEmpty {
                Text(subtitle)
                    .font(.caption2.weight(.medium).monospacedDigit())
                    .foregroundStyle(subtitleColor ?? theme.textSecondary)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sgskCard(cornerRadius: 12, padding: 12)
        .modifier(OptionalAccessibilityId(id: accessibilityId))
    }
}

private struct OptionalAccessibilityId: ViewModifier {
    let id: String?
    func body(content: Content) -> some View {
        if let id {
            content.accessibilityIdentifier(id)
        } else {
            content
        }
    }
}

struct AssetBadgePill: View {
    @Environment(\.sgskTheme) private var theme
    let assetType: String
    let lang: AppLanguage

    var body: some View {
        let color = SgskFormatters.assetColor(assetType, theme: theme)
        Text(SgskFormatters.assetTypeLabel(assetType, lang: lang))
            .font(.caption2.weight(.semibold))
            .foregroundStyle(color)
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(color.opacity(0.14))
            .clipShape(Capsule())
    }
}

struct TopBarActions: View {
    @Environment(\.sgskTheme) private var theme
    let settingsStore: SettingsStore
    let onCurrencyToggle: () -> Void
    let onOpenSettings: () -> Void

    var body: some View {
        HStack(spacing: 10) {
            Button(action: onCurrencyToggle) {
                Text(settingsStore.currency.rawValue)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(theme.primary)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(theme.primarySoft)
                    .clipShape(Capsule())
            }
            .accessibilityIdentifier("currency-toggle-btn")

            Button {
                settingsStore.privacyMode.toggle()
            } label: {
                Image(systemName: settingsStore.privacyMode ? "eye.slash" : "eye")
                    .font(.subheadline)
                    .foregroundStyle(theme.textSecondary)
            }
            .accessibilityIdentifier("privacy-toggle-btn")

            Button(action: onOpenSettings) {
                Image(systemName: "gearshape")
                    .font(.subheadline)
                    .foregroundStyle(theme.textSecondary)
            }
            .accessibilityIdentifier("settings-btn")
        }
    }
}
