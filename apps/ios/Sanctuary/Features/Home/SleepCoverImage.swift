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

    // Keep immutable public covers on disk between launches. HTTP cache headers still
    // govern ticketed/private responses; audio never uses this session.
    private static let coverSession: URLSession = {
        let configuration = URLSessionConfiguration.default
        configuration.urlCache = URLCache(memoryCapacity: 16 * 1024 * 1024,
            diskCapacity: 128 * 1024 * 1024, diskPath: "sleep-covers")
        return URLSession(configuration: configuration)
    }()

    init(session: URLSession? = nil) {
        self.session = session ?? Self.coverSession
        images.totalCostLimit = 48 * 1024 * 1024
        images.countLimit = 64
    }

    nonisolated private static func decode(_ data: Data) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceThumbnailMaxPixelSize: 1024,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceShouldCacheImmediately: true
              ] as CFDictionary) else { return nil }
        return UIImage(cgImage: thumbnail)
    }

    func prefetch(_ urls: [URL]) async {
        // Bound downloads/decodes instead of competing with every Home request.
        var seen = Set<URL>()
        let urls = urls.filter { seen.insert($0).inserted }
        for start in stride(from: 0, to: urls.count, by: 3) {
            guard !Task.isCancelled else { return }
            await withTaskGroup(of: Void.self) { group in
                for url in urls[start..<min(start + 3, urls.count)] {
                    group.addTask { _ = await self.load(url) }
                }
            }
        }
    }

    func image(for url: URL) -> UIImage? { images.object(forKey: url as NSURL) }

    func load(_ url: URL) async -> UIImage? {
        if let image = image(for: url) { return image }
        if let task = pending[url] { return await task.value }
        let task = Task<UIImage?, Never> { [session] in
            guard let (data, response) = try? await session.data(from: url),
                  let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else { return nil }
            // ImageIO decoding must not block Home scrolling on the main actor.
            return await Task.detached(priority: .utility) {
                Self.decode(data)
            }.value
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
            image = url.flatMap { SleepCoverCache.shared.image(for: $0) }
            guard let url, let loaded = await SleepCoverCache.shared.load(url), !Task.isCancelled else { return }
            image = loaded
        }
    }
}
