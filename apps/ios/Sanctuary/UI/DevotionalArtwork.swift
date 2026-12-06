import SwiftUI

/// Feather the painting itself (not its letterbox) so portrait and landscape art
/// both dissolve into the existing page background without cropping the subject.
struct DevotionalArtwork: View {
    let url: URL
    var height: CGFloat = 240

    private let edges = Gradient(stops: [
        .init(color: .clear, location: 0), .init(color: .white, location: 0.075),
        .init(color: .white, location: 0.925), .init(color: .clear, location: 1)
    ])

    var body: some View {
        AsyncImage(url: url) { phase in
            switch phase {
            case .success(let image):
                image.resizable().scaledToFit()
                    .mask(LinearGradient(gradient: edges, startPoint: .leading, endPoint: .trailing))
                    .mask(LinearGradient(gradient: edges, startPoint: .top, endPoint: .bottom))
                    .frame(maxWidth: .infinity)
                    .frame(height: height)
            case .empty:
                ProgressView().frame(maxWidth: .infinity).frame(height: height)
            default:
                EmptyView()
            }
        }
        .accessibilityHidden(true)
    }
}
