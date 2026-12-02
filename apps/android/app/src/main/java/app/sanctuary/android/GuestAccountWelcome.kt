package app.sanctuary.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sanctuary.android.ui.sanctuaryStrings
import app.sanctuary.android.ui.theme.*

@Composable
internal fun GuestAccountWelcome(
    busy: Boolean, message: String?, isError: Boolean,
    onLogin: () -> Unit, onRegister: () -> Unit
) {
    val strings = sanctuaryStrings()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(strings.t("me.guest.title"), color = Color.White, fontSize = 32.sp,
            lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(strings.t("me.guest.body"), color = SanctuaryMuted, fontSize = 18.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (!message.isNullOrBlank()) Text(message,
            color = if (isError) Color(0xFFFFD9DD) else SanctuaryTabActive, textAlign = TextAlign.Center)
        Button(onClick = onLogin, enabled = !busy, shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = SanctuaryTabActive, contentColor = SanctuaryGradientTop),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("guest-login")) {
            Text(strings.t("me.guest.login"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text(strings.t("me.guest.new"), color = SanctuaryMuted, textAlign = TextAlign.Center)
            TextButton(onClick = onRegister, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).testTag("guest-register")) {
                Text(strings.t("me.guest.register"), color = SanctuaryTabActive, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun AccountPrimaryButton(title: String, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled && !busy, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = SanctuaryTabActive, contentColor = SanctuaryGradientTop),
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = SanctuaryGradientTop, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
