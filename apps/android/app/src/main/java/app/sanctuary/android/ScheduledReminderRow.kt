package app.sanctuary.android

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sanctuary.android.ui.sanctuaryStrings
import app.sanctuary.android.ui.theme.*
import coil3.compose.AsyncImage

@Composable
internal fun ScheduledReminderRow(
    reminder: AndroidReminderScheduler.ItemReminder,
    imageUrl: String?,
    formattedTime: String,
    waiting: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    val l10n = sanctuaryStrings()
    var expanded by remember { mutableStateOf(false) }
    var confirmingRemoval by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("reminder:${reminder.destination}"),
        shape = RoundedCornerShape(20.dp), color = SanctuaryCard,
        border = BorderStroke(1.dp, SanctuaryCardBorder)
    ) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Box(Modifier.size(56.dp, 68.dp).testTag("thumbnail:${reminder.destination}")
                    .clip(RoundedCornerShape(12.dp)).background(SanctuaryCardSoft),
                    contentAlignment = Alignment.Center) {
                    if (imageUrl != null) AsyncImage(model = imageUrl, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().testTag("image:${reminder.destination}"))
                    else Icon(Icons.Filled.MenuBook, contentDescription = null, tint = SanctuaryTabActive,
                        modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f).testTag("text:${reminder.destination}"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(reminder.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = SanctuaryTabActive, modifier = Modifier.size(14.dp))
                        Text(formattedTime, color = SanctuaryTabActive, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(l10n.t("reminders.manage.daily"), color = SanctuaryMuted, fontSize = 13.sp)
                    if (waiting) Text(l10n.t("reminders.manage.waiting"), color = Color(0xFFFFC67D), fontSize = 13.sp)
                }
            }
            Box {
                IconButton(onClick = { expanded = true }, enabled = !busy,
                    modifier = Modifier.size(44.dp).testTag("actions:${reminder.destination}")) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = l10n.t("reminders.manage.actions") + ": " + reminder.title,
                        tint = SanctuaryTabActive)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(l10n.t("itemReminder.edit")) },
                        leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                        enabled = !busy, modifier = Modifier.testTag("edit:${reminder.destination}"),
                        onClick = { expanded = false; onEdit() })
                    DropdownMenuItem(
                        text = { Text(l10n.t("itemReminder.remove"), color = Color(0xFFFFA6A6)) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFFFFA6A6)) },
                        enabled = !busy, modifier = Modifier.testTag("delete:${reminder.destination}"),
                        onClick = { expanded = false; confirmingRemoval = true })
                }
            }
        }
    }
    if (confirmingRemoval) AlertDialog(
        onDismissRequest = { confirmingRemoval = false },
        title = { Text(l10n.t("reminders.manage.removeConfirm")) },
        text = { Text(reminder.title + "\n" + l10n.t("reminders.manage.removeBody")) },
        confirmButton = {
            TextButton(enabled = !busy, onClick = { confirmingRemoval = false; onRemove() },
                modifier = Modifier.testTag("confirm-remove:${reminder.destination}")) {
                Text(l10n.t("itemReminder.remove"), color = Color(0xFFFFA6A6))
            }
        },
        dismissButton = { TextButton(onClick = { confirmingRemoval = false }) { Text(l10n.t("common.cancel")) } }
    )
}

internal fun showReminderTimePicker(
    context: android.content.Context,
    reminder: AndroidReminderScheduler.ItemReminder,
    title: String,
    onTimeSelected: (Int, Int) -> Unit
): android.app.TimePickerDialog =
    android.app.TimePickerDialog(context, { _, hour, minute -> onTimeSelected(hour, minute) },
        reminder.hour, reminder.minute, android.text.format.DateFormat.is24HourFormat(context))
        .apply { setTitle(title); show() }
