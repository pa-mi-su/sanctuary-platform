package app.sanctuary.android

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sanctuary.android.ui.sanctuaryStrings

@Composable
internal fun DetailActionRow(
    favorite: Boolean, onFavorite: () -> Unit, onShare: () -> Unit,
    reminder: (@Composable () -> Unit)? = null
) {
    val strings = sanctuaryStrings()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f)) {
            DetailAction(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                strings.t(if (favorite) "action.saved" else "action.save"),
                strings.t(if (favorite) "detail.favorite.saved" else "detail.favorite.add"),
                active = favorite, onClick = onFavorite)
        }
        if (reminder != null) Box(Modifier.weight(1f)) { reminder() }
        Box(Modifier.weight(1f)) {
            DetailAction(Icons.Filled.Share, strings.t("rosary.share"), onClick = onShare)
        }
    }
}

@Composable
internal fun DetailAction(icon: ImageVector, caption: String, description: String = caption,
                          active: Boolean? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = (if (active == true) Color(0xFF97E3F0) else Color.White).copy(alpha = if (enabled) 1f else .55f)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 76.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description; if (active != null) selected = active }
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(caption, modifier = Modifier.clearAndSetSemantics {}, fontSize = 13.sp, lineHeight = 17.sp,
            color = tint, textAlign = TextAlign.Center)
    }
}
