import Foundation

/// Resolve the personal header without showing a surname or an email address.
func firstNameForHeader(_ candidates: [String?]) -> String? {
    candidates.compactMap { value -> String? in
        guard let first = value?.split(whereSeparator: { $0.isWhitespace }).first,
              !first.contains("@") else { return nil }
        return String(first)
    }.first
}
