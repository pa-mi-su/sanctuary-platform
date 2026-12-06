import SwiftUI

struct DetailActionLabel: View {
    let symbol: String
    let caption: String
    var active = false

    var body: some View {
        VStack(spacing: 5) {
            Image(systemName: symbol)
                .font(.system(size: 44, weight: .regular))
                .frame(height: 44)
                .accessibilityHidden(true)
            Text(caption)
                .font(.footnote.weight(.medium))
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .foregroundStyle(active ? AppTheme.tabActive : Color.white)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: 76)
        .contentShape(Rectangle())
    }
}

struct DetailActionRow: View {
    let kind: SharedContentKind
    let slug: String
    let title: String
    let isFavorite: Bool
    let onFavorite: () -> Void
    @EnvironmentObject private var localization: LocalizationManager

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            Button(action: onFavorite) {
                DetailActionLabel(symbol: isFavorite ? "heart.fill" : "heart",
                                  caption: localization.t(isFavorite ? "action.saved" : "action.save"), active: isFavorite)
            }
            .accessibilityLabel(localization.t(isFavorite ? "detail.savedFavorites" : "detail.addFavorites"))
            .accessibilityAddTraits(isFavorite ? .isSelected : [])
            if kind != .saint {
                ContentReminderButton(kind: kind.rawValue, slug: slug, title: title, actionRow: true)
            }
            ShareLink(item: SharedContentLink(kind: kind, slug: slug).shareText(title: title)) {
                DetailActionLabel(symbol: "square.and.arrow.up", caption: localization.t("rosary.share"))
            }
            .accessibilityLabel(localization.t("rosary.share"))
        }
        .frame(maxWidth: .infinity)
        .buttonStyle(.plain)
    }
}
