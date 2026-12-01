package app.sanctuary.android

import android.graphics.drawable.BitmapDrawable
import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class NotificationBrandingTest {
    @Test fun notificationsUseTheBrandSymbolAndBlueGoldArtwork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val notification = NotificationCompat.Builder(context, "icon-test")
            .sanctuaryIcons(context).setContentTitle("Icon test").build()
        assertEquals(R.drawable.ic_notification, notification.smallIcon.resId)
        assertNotNull(notification.smallIcon.loadDrawable(context))
        val artwork = notification.getLargeIcon().loadDrawable(context) as BitmapDrawable
        // NotificationCompat may shrink the artwork to the device notification size.
        assertTrue(artwork.bitmap.width in 1..128)
        assertEquals(artwork.bitmap.width, artwork.bitmap.height)
        // The approved artwork has a dark blue corner, unlike the retired green icon.
        val corner = artwork.bitmap.getPixel(0, 0)
        assertTrue(android.graphics.Color.blue(corner) > android.graphics.Color.green(corner))
        assertEquals(255, android.graphics.Color.alpha(corner))
    }
}
