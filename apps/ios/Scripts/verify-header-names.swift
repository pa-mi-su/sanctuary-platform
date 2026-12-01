import Foundation

@main struct HeaderNamesCheck {
    static func main() {
        precondition(firstNameForHeader(["  Paul  ", "Other Name"]) == "Paul")
        precondition(firstNameForHeader([nil, "  Mary Jane Smith  "]) == "Mary")
        precondition(firstNameForHeader(["", "\n\t", "Łukasz\tNowak"]) == "Łukasz")
        precondition(firstNameForHeader([nil, "person@example.com", ""]) == nil)
        precondition(firstNameForHeader(["person@example.com", "Ana García"]) == "Ana")
        print("Header names: first-name preference, whitespace, fallback, Unicode, and email privacy passed")
    }
}
