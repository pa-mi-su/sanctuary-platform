package app.sanctuary.android

import android.content.ComponentName
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

class SpokenMediaPlayerTest {
    @get:Rule val compose = createComposeRule()
    @Test fun storyContinuesWhenLocked() = exerciseLock(preload = true)
    @Test fun rosaryContinuesWhenLocked() = exerciseLock(preload = false)

    private fun exerciseLock(preload: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val audio = context.getSystemService(AudioManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val mode = audio.ringerMode
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
        InstrumentationRegistry.getArguments().getString("expectedRingerMode")?.let { assertEquals(it.toInt(), mode) }
        // Silence is intentional; the real system player clock and audio routing are what we verify.
        val size = 16_000 * 60
        val fixture = File.createTempFile("screen-lock", ".wav", context.cacheDir)
        val bytes = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(8000); putInt(16000)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(size)
        }
        fixture.writeBytes(bytes.array())
        val control = MediaController.Builder(context, SessionToken(context, ComponentName(context, NarrationService::class.java)))
            .setApplicationLooper(android.os.Looper.getMainLooper()).buildAsync()
        fun shell(cmd: String) = instrumentation.uiAutomation.executeShellCommand(cmd).use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
        fun until(check: () -> Boolean) {
            val end = SystemClock.elapsedRealtime() + 10_000
            while (!check()) { assertTrue("Timed out waiting for playback state", SystemClock.elapsedRealtime() < end); SystemClock.sleep(80) }
        }
        try {
            val p = control.get(8, TimeUnit.SECONDS)
            lateinit var reader: NarrationPlayback
            compose.setContent { reader = rememberNarrationPlayback(fixture.absolutePath, "Test narration", preload) }
            compose.waitUntil(8000) { reader.connected }
            if (preload) compose.runOnIdle {
                reader.setSpeed(.75f)
                assertFalse(p.playWhenReady)
            }
            compose.runOnIdle { reader.toggle() }
            fun position(): Long { var value = 0L; instrumentation.runOnMainSync { value = p.currentPosition }; return value }
            fun running(): Boolean { var value = false; instrumentation.runOnMainSync { value = p.isPlaying }; return value }
            until { running() && position() > 200 }
            if (preload) {
                compose.runOnIdle {
                    assertEquals(.75f, p.playbackParameters.speed, 0f)
                    reader.setSpeed(1.5f)
                }
                until { var rate = 0f; instrumentation.runOnMainSync { rate = p.playbackParameters.speed }; rate == 1.5f }
            }
            assertTrue(audio.activePlaybackConfigurations.any {
                it.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA &&
                    it.audioAttributes.contentType == android.media.AudioAttributes.CONTENT_TYPE_SPEECH
            })
            shell("input keyevent KEYCODE_SLEEP")
            until { !power.isInteractive }
            val locked = position()
            until { running() && position() > locked + 1200 }
            shell("cmd media_session dispatch pause")
            until { !running() }
            val paused = position()
            SystemClock.sleep(400)
            assertTrue(kotlin.math.abs(position() - paused) < 150)
            shell("cmd media_session dispatch play")
            until { running() && position() > paused + 500 }
            if (preload) instrumentation.runOnMainSync {
                assertEquals(1.5f, p.playbackParameters.speed, 0f)
                assertEquals(1f, p.playbackParameters.pitch, 0f)
            }
            shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard")
            compose.waitUntil(5000) { reader.playing && reader.position > paused }
            assertEquals(mode, audio.ringerMode)
            assertEquals(volume, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertEquals(muted, audio.isStreamMute(AudioManager.STREAM_MUSIC))
        } finally {
            shell("input keyevent KEYCODE_WAKEUP"); shell("wm dismiss-keyguard")
            instrumentation.runOnMainSync { MediaController.releaseFuture(control) }
            fixture.delete()
        }
    }
}
