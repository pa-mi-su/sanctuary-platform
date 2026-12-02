package app.sanctuary.android

import android.media.AudioAttributes
import android.media.AudioManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SpokenMediaPlayerTest {
    @Test fun narrationUsesMediaWithoutChangingRingerOrMediaVolume() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val audio = context.getSystemService(AudioManager::class.java)
        val mode = audio.ringerMode
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
        InstrumentationRegistry.getArguments().getString("expectedRingerMode")?.let {
            assertEquals("Run under the intended ringer setting", it.toInt(), mode)
        }
        // A local silent WAV exercises real playback without a network or audible test tone.
        val dataSize = 8000 * 2 * 2
        val wav = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(8000); putInt(16000)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(dataSize)
            put(ByteArray(dataSize))
        }.array()
        val file = File.createTempFile("narration-test", ".wav", context.cacheDir)
        val player = createSpokenMediaPlayer()
        try {
            file.writeBytes(wav)
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.start()
            val deadline = SystemClock.uptimeMillis() + 2000
            while (player.currentPosition < 100 && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(20)
            assertTrue("Playback advances", player.currentPosition >= 100)
            assertTrue("The actual player is routed as spoken media",
                audio.activePlaybackConfigurations.any {
                    it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA &&
                        it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_SPEECH
                })
            assertEquals(mode, audio.ringerMode)
            assertEquals(volume, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertEquals(muted, audio.isStreamMute(AudioManager.STREAM_MUSIC))
            player.pause()
            assertFalse(player.isPlaying)
        } finally {
            player.release()
            file.delete()
        }
    }
}
