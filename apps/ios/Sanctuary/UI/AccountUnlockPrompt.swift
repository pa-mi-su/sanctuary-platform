import SwiftUI

struct AccountUnlockPrompt: View {
    var bodyKey = "sleep.unlockBody"
    var accessibilityID = "sleep.unlockPrompt"
    let onSignIn: () -> Void
    let onRegister: () -> Void
    let onDismiss: () -> Void

    @EnvironmentObject private var localization: LocalizationManager
    @AccessibilityFocusState private var headingFocused: Bool

    private let surface = Color(hex: "#0D3345")
    private let secondary = Color(hex: "#245B70")
    private let ink = Color(hex: "#081724")

    var body: some View {
        ZStack {
            Color.black.opacity(0.82)
                .ignoresSafeArea()
                .onTapGesture(perform: onDismiss)
                .accessibilityHidden(true)

            ViewThatFits(in: .vertical) {
                panel.fixedSize(horizontal: false, vertical: true)
                ScrollView { panel }
            }
            .frame(maxWidth: 420)
            .padding(20)
            .accessibilityAction(.escape, onDismiss)
            .onAppear { headingFocused = true }
        }
    }

    private var panel: some View {
        let shape = RoundedRectangle(cornerRadius: 20)
        return VStack(alignment: .leading, spacing: 20) {
            Text(localization.t("sleep.unlock"))
                .font(.title3.bold())
                .foregroundStyle(AppTheme.glowGold)
                .accessibilityAddTraits(.isHeader)
                .accessibilityFocused($headingFocused)

            Text(localization.t(bodyKey))
                .font(.body)
                .foregroundStyle(AppTheme.tabInactive)
                .fixedSize(horizontal: false, vertical: true)

            VStack(spacing: 12) {
                action("sleep.login", primary: true, perform: onSignIn)
                action("sleep.register", perform: onRegister)
                action("sleep.dismiss", perform: onDismiss)
            }
        }
        .padding(20)
        .background(surface, in: shape)
        .overlay { shape.strokeBorder(AppTheme.glowGold.opacity(0.65), lineWidth: 1) }
        .shadow(color: .black.opacity(0.3), radius: 20, y: 10)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier(accessibilityID)
    }

    private func action(_ key: String, primary: Bool = false, perform: @escaping () -> Void) -> some View {
        Button(action: perform) {
            Text(localization.t(key))
                .font(.headline)
                .multilineTextAlignment(.center)
                .foregroundStyle(primary ? ink : .white)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity, minHeight: 48)
                .background(primary ? AppTheme.glowGold : secondary, in: Capsule())
                .overlay { Capsule().strokeBorder(primary ? .clear : AppTheme.tabInactive, lineWidth: 1) }
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier(key)
    }
}

