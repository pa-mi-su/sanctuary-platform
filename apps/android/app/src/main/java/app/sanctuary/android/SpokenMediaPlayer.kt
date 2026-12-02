package app.sanctuary.android

import android.media.AudioAttributes
import android.media.MediaPlayer

/** Narration follows media volume, independently of the ringer's silent setting. */
internal fun createSpokenMediaPlayer(): MediaPlayer = MediaPlayer().apply {
    setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    )
}
