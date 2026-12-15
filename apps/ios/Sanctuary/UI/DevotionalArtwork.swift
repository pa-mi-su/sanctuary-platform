import SwiftUI

private struct ReaderArtworkHeightKey: EnvironmentKey {
    static let defaultValue: CGFloat = 400
}

extension View {
    /// Measure outside the scroll view: rotation, sheets and split view can all
    /// give the reader less space than the physical screen.
    func sizeReaderArtworkToViewport() -> some View {
        GeometryReader { viewport in
            self.environment(\.readerArtworkHeight, min(430, max(160, viewport.size.height * 0.55)))
        }
    }
}

private extension EnvironmentValues {
    var readerArtworkHeight: CGFloat {
        get { self[ReaderArtworkHeightKey.self] }
        set { self[ReaderArtworkHeightKey.self] = newValue }
    }
}

private struct PortraitLayout: Layout {
    let height: CGFloat
    let widthFraction: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? height
        let art = subviews.first?.sizeThatFits(.init(width: width * widthFraction, height: height))
        return CGSize(width: width, height: min(height, art?.height ?? 0))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center,
                              proposal: .init(width: bounds.width * widthFraction, height: bounds.height))
    }
}

/// Feather the painting itself (not its letterbox) so portrait and landscape art
/// both dissolve into the existing page background without cropping the subject.
struct DevotionalArtwork: View {
    let url: URL
    var height: CGFloat? = nil
    var widthFraction: CGFloat = 0.98
    @Environment(\.readerArtworkHeight) private var readerHeight

    private let edges = Gradient(stops: [
        .init(color: .clear, location: 0), .init(color: .white, location: 0.045),
        .init(color: .white, location: 0.955), .init(color: .clear, location: 1)
    ])

    var body: some View {
        AsyncImage(url: url) { phase in
            switch phase {
            case .success(let image):
                PortraitLayout(height: height ?? readerHeight, widthFraction: widthFraction) {
                    image.resizable().scaledToFit()
                        .mask(LinearGradient(gradient: edges, startPoint: .leading, endPoint: .trailing))
                        .mask(LinearGradient(gradient: edges, startPoint: .top, endPoint: .bottom))
                }
            case .empty:
                ProgressView().frame(maxWidth: .infinity).frame(height: height ?? readerHeight)
            default:
                EmptyView()
            }
        }
        .accessibilityHidden(true)
    }
}
