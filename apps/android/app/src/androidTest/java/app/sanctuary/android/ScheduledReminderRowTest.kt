package app.sanctuary.android

import android.app.TimePickerDialog
import android.content.DialogInterface
import android.widget.TimePicker
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ScheduledReminderRowTest {
    @get:Rule val compose = createComposeRule()
    private val id = "https://mydailysanctuary.com/prayers/angelus"
    private val item = AndroidReminderScheduler.ItemReminder(id, "The Angelus", 12, 0)

    @Test fun editMenuOpensPickerAndSavesTheNewTimeForTheSameReminder() {
        var record by mutableStateOf(item)
        var picker: TimePickerDialog? = null
        var opens = 0
        compose.setContent {
            MaterialTheme {
                val context = LocalContext.current
                ScheduledReminderRow(record, null, "%02d:%02d".format(record.hour,record.minute), false, false,
                    onOpen = { opens++ },
                    onEdit = {
                        picker = showReminderTimePicker(context, record, "Edit reminder") { hour, minute ->
                            record = record.copy(hour = hour, minute = minute)
                        }
                    }, onRemove = {})
            }
        }
        compose.onNodeWithText("The Angelus").performClick()
        compose.runOnIdle { assertEquals(1, opens) }
        compose.onNodeWithTag("edit:$id").assertDoesNotExist()
        compose.onNodeWithTag("actions:$id").performClick()
        compose.onNodeWithTag("edit:$id").performClick()
        compose.runOnIdle {
            val dialog = checkNotNull(picker)
            assertTrue(dialog.isShowing)
            val viewId = dialog.context.resources.getIdentifier("timePicker", "id", "android")
            val clock = checkNotNull(dialog.findViewById<TimePicker>(viewId))
            clock.hour = 16; clock.minute = 30
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        }
        compose.onNodeWithText("16:30").assertIsDisplayed()
        compose.runOnIdle { assertEquals(id, record.destination); assertEquals(item.title, record.title) }
    }

    @Test fun removeRequiresConfirmationAndLeavesOtherRemindersAlone() {
        var visible by mutableStateOf(true)
        var removals = 0
        compose.setContent {
            MaterialTheme {
                Column {
                    if (visible) ScheduledReminderRow(item, null, "12:00", false, false, {}, {},
                        onRemove = { removals++; visible = false })
                    ScheduledReminderRow(item.copy(destination = "other", title = "Other prayer"),
                        null, "15:00", false, false, {}, {}, {})
                }
            }
        }
        compose.onNodeWithText("Clear all reminders").assertDoesNotExist()
        compose.onNodeWithTag("actions:$id").performClick()
        compose.onNodeWithTag("delete:$id").performClick()
        compose.runOnIdle { assertEquals(0, removals) }
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("The Angelus").assertIsDisplayed()
        compose.onNodeWithTag("actions:$id").performClick()
        compose.onNodeWithTag("delete:$id").performClick()
        compose.onNodeWithTag("confirm-remove:$id").performClick()
        compose.runOnIdle { assertEquals(1, removals) }
        compose.onNodeWithTag("reminder:$id").assertDoesNotExist()
        compose.onNodeWithText("Other prayer").assertIsDisplayed()
    }

    @Test fun largeTextKeepsTheMenuWithinTheCompactRow() {
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,1.6f)) {
                    Box(Modifier.width(320.dp)) {
                        ScheduledReminderRow(item.copy(title = "The Chaplet of Divine Mercy"),
                            null,"15:00",false,false,{},{},{})
                    }
                }
            }
        }
        val row = compose.onNodeWithTag("reminder:$id").fetchSemanticsNode().boundsInRoot
        val text = compose.onNodeWithTag("text:$id",true).fetchSemanticsNode().boundsInRoot
        val menu = compose.onNodeWithTag("actions:$id").fetchSemanticsNode().boundsInRoot
        assertTrue(text.right <= menu.left)
        assertTrue(menu.right <= row.right && menu.bottom <= row.bottom)
        compose.onNodeWithTag("actions:$id").performClick()
        compose.onNodeWithTag("edit:$id").assertIsDisplayed()
        compose.onNodeWithTag("delete:$id").assertIsDisplayed()
    }
}
