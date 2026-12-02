import SwiftUI
import UIKit
import ImageIO

/// Cover artwork only. Audio requests and playback authorization never use this cache.
@MainActor
final class SleepCoverCache {
    static let shared = SleepCoverCache()
    private let images = NSCache<NSURL, UIImage>()
    private var pending: [URL: Task<UIImage?, Never>] = [:]
    private let session: URLSession

    init(session: URLSession = .shared) {
        self.session = session
        images.totalCostLimit = 48 * 1024 * 1024
        images.countLimit = 64
    }

    func image(for url: URL) -> UIImage? { images.object(forKey: url as NSURL) }

    func load(_ url: URL) async -> UIImage? {
        if let image = image(for: url) { return image }
        if let task = pending[url] { return await task.value }
        let task = Task<UIImage?, Never> { [session] in
            guard let (data, response) = try? await session.data(from: url),
                  let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
                  let source = CGImageSourceCreateWithData(data as CFData, nil),
                  let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceThumbnailMaxPixelSize: 1600,
                    kCGImageSourceCreateThumbnailWithTransform: true
                  ] as CFDictionary) else { return nil }
            return UIImage(cgImage: thumbnail)
        }
        pending[url] = task
        let image = await task.value
        pending[url] = nil
        if let image {
            images.setObject(image, forKey: url as NSURL,
                             cost: (image.cgImage?.bytesPerRow ?? 0) * (image.cgImage?.height ?? 0))
        }
        return image
    }
}

struct SleepCoverImage: View {
    let url: URL?
    let contentMode: ContentMode
    @State private var image: UIImage?

    init(url: URL?, contentMode: ContentMode) {
        self.url = url
        self.contentMode = contentMode
        _image = State(initialValue: url.flatMap { SleepCoverCache.shared.image(for: $0) })
    }

    var body: some View {
        Group {
            if let image { Image(uiImage: image).resizable().aspectRatio(contentMode: contentMode) }
            else { AppTheme.cardBackgroundSoft }
        }
        .task(id: url) {
            guard let url, let loaded = await SleepCoverCache.shared.load(url), !Task.isCancelled else { return }
            image = loaded
        }
    }
}
