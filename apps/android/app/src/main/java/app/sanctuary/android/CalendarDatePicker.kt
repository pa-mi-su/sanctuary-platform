package app.sanctuary.android

import android.app.DatePickerDialog
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.sanctuary.android.ui.sanctuaryStrings
import java.time.LocalDate

/** The parent saves the draft civil date. Only OK commits it to the calendar. */
@Composable
internal fun CalendarDatePicker(
    draft: LocalDate,
    onDraftChange: (LocalDate) -> Unit,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val locale = sanctuaryStrings().language.locale
    val change by rememberUpdatedState(onDraftChange)
    val confirm by rememberUpdatedState(onConfirm)
    val dismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(context, locale) {
        val localized = ContextThemeWrapper(context, R.style.Theme_Sanctuary_Picker).apply {
            applyOverrideConfiguration(Configuration().apply { setLocale(locale) })
        }
        val dialog = DatePickerDialog(localized, R.style.Theme_Sanctuary_Picker,
            { _, year, month, day -> confirm(LocalDate.of(year, month + 1, day)) },
            draft.year, draft.monthValue - 1, draft.dayOfMonth)
        dialog.datePicker.setOnDateChangedListener { _, year, month, day ->
            change(LocalDate.of(year, month + 1, day))
        }
        dialog.setOnCancelListener { dismiss() }
        dialog.show()
        onDispose {
            // Disposing the old Activity window is not a user cancellation.
            dialog.setOnCancelListener(null)
            dialog.dismiss()
        }
    }
}
