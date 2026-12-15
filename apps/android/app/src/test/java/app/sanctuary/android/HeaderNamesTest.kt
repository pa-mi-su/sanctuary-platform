package app.sanctuary.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeaderNamesTest {
    @Test fun prefersAccountFirstName() = assertEquals("Paul", firstNameForHeader("  Paul  ", "Other Name"))
    @Test fun extractsOnlyFirstNameFromFallback() = assertEquals("Mary", firstNameForHeader(null, "  Mary Jane Smith  "))
    @Test fun handlesWhitespaceAndUnicode() = assertEquals("Łukasz", firstNameForHeader("", "\n\t", "Łukasz\tNowak"))
    @Test fun neverUsesAnEmailForTheHeader() = assertNull(firstNameForHeader(null, "person@example.com", ""))
    @Test fun skipsEmailForUsableName() = assertEquals("Ana", firstNameForHeader("person@example.com", "Ana García"))
}
