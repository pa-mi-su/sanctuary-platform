// Opt-in read-only DEV check; no credentials or tokens are printed or embedded.
import Foundation

@main struct LiveDevAccountCheck {
    static func main() async throws {
        let path = CommandLine.arguments[1]
        let data = try Data(contentsOf: URL(fileURLWithPath: path))
        let credentials = try JSONDecoder().decode(Credentials.self, from: data)
        let api = SanctuaryAPIClient(baseURL: URL(string: "https://dev-api.mydailysanctuary.com")!)
        let session = try await api.login(APIAuthLoginRequest(email: credentials.email, password: credentials.password))
        _ = try await api.me(token: session.idToken)
        _ = try await api.favorites(token: session.idToken)
        _ = try await api.contentReminders(token: session.idToken)
        let active = try await api.novenaCommitments(token: session.idToken).filter { $0.status == "active" }
        precondition(active.count == 1 && active[0].currentDay == 1 && active[0].completedDays.isEmpty,
                     "The web restart fixture did not reach the native API client")
        print("Live iOS DEV API client: login, profile, favorites, reminders and restarted day-one novena passed.")
    }
    private struct Credentials: Decodable { let email: String; let password: String }
}
