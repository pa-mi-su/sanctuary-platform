import Foundation
import UserNotifications

struct AccountContentReminder: Codable, Identifiable, Sendable, Equatable {
    let kind: String
    let slug: String
    let title: String
    let hour: Int
    let minute: Int
    var id: String { "\(kind)/\(slug)" }
    func notificationID(owner: String) -> String { "sanctuary.item.\(owner).\(kind).\(slug)" }
    @MainActor func notificationContent(language: AppLanguage) -> UNNotificationContent {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = LocalizationManager.text("itemReminder.notification", in: language)
        content.sound = .default
        content.userInfo = ["destination": "https://mydailysanctuary.com/\(kind)/\(slug)"]
        return content
    }
    var time: Date {
        Date(timeIntervalSince1970: TimeInterval(hour * 3600 + minute * 60))
    }
    var formattedTime: String {
        let formatter = DateFormatter(); formatter.timeStyle = .short; formatter.timeZone = TimeZone(secondsFromGMT: 0)
        return formatter.string(from: time)
    }
}

