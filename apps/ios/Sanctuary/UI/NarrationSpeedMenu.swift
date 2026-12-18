import SwiftUI

struct NarrationSpeedMenu: View {
    let language: String
    @Binding var speed: Float

    private var title: String {
        language == "pl" ? "Prędkość" : language == "es" ? "Velocidad" : "Playback speed"
    }

    private func label(for rate: Float) -> String {
        rate.formatted(.number.locale(Locale(identifier: language))) + "×"
    }

    var body: some View {
        Menu {
            Section(title) {
                Picker(title, selection: $speed) {
                    ForEach([Float(0.75), 1, 1.25, 1.5, 2], id: \.self) { rate in
                        Text(label(for: rate)).tag(rate)
                    }
                }
            }
        } label: {
            HStack(spacing: 7) {
                Image(systemName: "speedometer").font(.title2.weight(.semibold))
                    .foregroundStyle(AppTheme.tabActive)
                Text(label(for: speed)).monospacedDigit()
            }.font(.title3.weight(.semibold)).frame(minWidth: 60, minHeight: 48)
        }
        .accessibilityLabel(title)
        .accessibilityValue(label(for: speed))
    }
}
