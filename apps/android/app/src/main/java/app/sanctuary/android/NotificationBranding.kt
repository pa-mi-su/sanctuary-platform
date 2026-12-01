package app.sanctuary.android

import android.content.Context
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat

/** Share the approved app artwork across reminders and foreground announcements. */
internal fun NotificationCompat.Builder.sanctuaryIcons(context: Context): NotificationCompat.Builder =
    setSmallIcon(R.drawable.ic_notification)
        .setLargeIcon(
            BitmapFactory.decodeResource(
                context.resources,
                R.drawable.ic_launcher_foreground,
                BitmapFactory.Options().apply { inSampleSize = 8 }
            )
        )
