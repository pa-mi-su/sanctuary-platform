package app.sanctuary.android

import app.sanctuary.android.ui.AppLanguage
import app.sanctuary.android.ui.SanctuaryStrings
import org.junit.Assert.*
import org.junit.Test

class CompactFeastDateTest {
    @Test fun usesTheCalendarFieldsAndTheSelectedAppLanguage() {
        assertEquals("Feast date: Dec 6", SanctuaryStrings(AppLanguage.English).formatFeastDate(12, 6))
        assertTrue(SanctuaryStrings(AppLanguage.Spanish).formatFeastDate(12, 6)!!.startsWith("Fecha de la fiesta: 6 dic"))
        assertTrue(SanctuaryStrings(AppLanguage.Polish).formatFeastDate(12, 6)!!.startsWith("Data wspomnienia: 6 gru"))
    }

    @Test fun acceptsLeapDayButNeverShowsAnInvalidDate() {
        val strings = SanctuaryStrings(AppLanguage.English)
        assertEquals("Feast date: Feb 29", strings.formatFeastDate(2, 29))
        assertNull(strings.formatFeastDate(2, 30))
        assertNull(strings.formatFeastDate(0, 0))
    }
}
