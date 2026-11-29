import SwiftUI
import UIKit

@main struct CalendarLayoutHarness: App {
    var body: some Scene { WindowGroup { Text("Calendar layout QA").task { await check() } } }
    @MainActor private func check() async {
        let names = ["The Commemoration of All the Faithful Departed", "Święty Józef Oblubieniec Najświętszej Maryi Panny", "VeryLongUnbrokenSaintOrNovenaNameWithoutSpaces"]
        var failures: [String] = []
        var count = 0
        for width in [320.0, 360, 390, 430, 768] {
            for type: DynamicTypeSize in [.large, .xxxLarge, .accessibility5] {
                for name in names {
                    let tileWidth = (width - 40 - 6 * 10) / 7
                    let tile = UIHostingController(rootView: CalendarDateCell(day: 28, selected: false, isToday: false, season: .clear, label: name, action: {}).environment(\.dynamicTypeSize, type))
                    let tileSize = tile.sizeThatFits(in: CGSize(width: tileWidth, height: 1200))
                    if tileSize.width > tileWidth + 1 || tileSize.height < 72 || tileSize.height > 600 { failures.append("Tile \(width)/\(type): \(tileSize)") }
                    let day = UIHostingController(rootView: DayCard(title: "28", subtitle: name, imageURL: URL(string: "fixture://portrait"), onTap: {}).environmentObject(LocalizationManager()).environment(\.dynamicTypeSize, type))
                    let daySize = day.sizeThatFits(in: CGSize(width: width - 40, height: 1600))
                    if daySize.width > width - 39 || daySize.height < 144 || daySize.height > 1400 { failures.append("Day \(width)/\(type): \(daySize)") }
                    let primary = UIHostingController(rootView: AnyView(Button(name) {}.buttonStyle(PrimaryPillButtonStyle()).environment(\.dynamicTypeSize, type)))
                    let secondary = UIHostingController(rootView: AnyView(Button(name) {}.buttonStyle(SecondaryPillButtonStyle()).environment(\.dynamicTypeSize, type)))
                    for (label, controller) in [("Primary", primary), ("Secondary", secondary)] {
                        let size = controller.sizeThatFits(in: CGSize(width: width - 40, height: 1200))
                        if size.width > width - 39 || size.height < 44 || size.height > 1000 { failures.append("\(label) \(width)/\(type): \(size)") }
                    }
                    count += 4
                }
            }
        }
        let result: [String: Any] = ["passed": failures.isEmpty, "cases": count, "failures": failures]
        let directory = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        try? JSONSerialization.data(withJSONObject: result, options: [.prettyPrinted]).write(to: directory.appendingPathComponent("layout-results.json"), options: .atomic)
    }
}
