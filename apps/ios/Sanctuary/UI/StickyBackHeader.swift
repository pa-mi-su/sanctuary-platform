import SwiftUI

struct FloatingBackButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "arrow.left")
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(.white)
                .frame(width: 52, height: 52)
                .background(AppTheme.cardBackgroundSoft)
                .overlay(Circle().stroke(Color.white.opacity(0.12), lineWidth: 1))
                .clipShape(Circle())
                .shadow(color: .black.opacity(0.22), radius: 14, x: 0, y: 8)
        }
        .buttonStyle(.plain)
        .contentShape(Circle())
    }
}

extension View {
    func leftEdgeSwipeBack(enabled: Bool = true, _ action: @escaping () -> Void) -> some View {
        simultaneousGesture(
            DragGesture(minimumDistance: 14, coordinateSpace: .global)
                .onEnded { value in
                    guard enabled, completesLeftEdgeBack(
                        startX: value.startLocation.x,
                        horizontal: value.translation.width,
                        vertical: value.translation.height
                    ) else { return }
                    action()
                },
            including: enabled ? .all : .subviews
        )
    }
}
