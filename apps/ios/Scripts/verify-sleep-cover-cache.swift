// Isolated simulator app fixture. Compile alongside Features/Home/SleepCoverImage.swift,
// using a scene-enabled app bundle. Documents/result.json reports cache hit, concurrent
// request coalescing, failed-response retry, and retained successful-image checks.
import SwiftUI
import UIKit
struct AppTheme { static let cardBackgroundSoft = Color.gray }
final class Fixture: URLProtocol, @unchecked Sendable {
    static var requests = 0
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func startLoading() {
        Self.requests += 1
        let failed = request.url!.path == "/failure"
        let image = UIGraphicsImageRenderer(size: CGSize(width: 20, height: 20)).image { context in UIColor.red.setFill(); context.fill(CGRect(x: 0,y: 0,width: 20,height: 20)) }
        client?.urlProtocol(self, didReceive: HTTPURLResponse(url: request.url!,statusCode: failed ? 500 : 200,httpVersion: nil,headerFields:nil)!,cacheStoragePolicy:.notAllowed)
        client?.urlProtocol(self, didLoad: image.pngData()!)
        client?.urlProtocolDidFinishLoading(self)
    }
    override func stopLoading() {}
}
@main struct Audit: App {
    var body: some Scene { WindowGroup { Text("Cover cache audit").task {
        let config = URLSessionConfiguration.ephemeral; config.protocolClasses = [Fixture.self]
        let cache = SleepCoverCache(session: URLSession(configuration: config))
        let url = URL(string:"https://fixture.test/cover")!
        async let first = cache.load(url)
        async let second = cache.load(url)
        let images = await (first,second)
        var checks = [images.0 != nil && images.1 != nil, Fixture.requests == 1, cache.image(for:url) != nil]
        _ = await cache.load(url); checks.append(Fixture.requests == 1)
        let failure = URL(string:"https://fixture.test/failure")!
        _ = await cache.load(failure); _ = await cache.load(failure)
        checks.append(cache.image(for:failure) == nil && Fixture.requests == 3)
        checks.append(cache.image(for:url) != nil)
        let data = try! JSONSerialization.data(withJSONObject: ["passed":checks.allSatisfy{$0},"checks":checks,"requests":Fixture.requests])
        try! data.write(to: FileManager.default.urls(for:.documentDirectory,in:.userDomainMask)[0].appendingPathComponent("result.json"))
    } } }
}
