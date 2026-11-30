package app.sanctuary.android

import app.sanctuary.android.data.AuthHeaderInterceptor
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class AuthHeaderInterceptorTest {
    private fun receivedAuthorization(path: String, token: String?): String? {
        ServerSocket(0).use { server ->
            server.soTimeout = 5000
            val headers = CompletableFuture<List<String>>()
            val worker = thread {
                try {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        val lines = mutableListOf<String>()
                        while (true) { val line = reader.readLine() ?: break; if (line.isEmpty()) break; lines.add(line) }
                        headers.complete(lines)
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    }
                } catch (error: Exception) { headers.completeExceptionally(error) }
            }
            val client = OkHttpClient.Builder().addInterceptor(AuthHeaderInterceptor { token }).build()
            client.newCall(Request.Builder().url("http://127.0.0.1:${server.localPort}$path").build()).execute().use {
                assertEquals(200, it.code)
            }
            worker.join(5000)
            return headers.get(5, TimeUnit.SECONDS).firstOrNull { it.startsWith("Authorization:", true) }
        }
    }

    @Test fun memberProgressAndLearningContentReceiveBearerAuthentication() {
        for (path in listOf("/me", "/me/learn/profile", "/content/learn/library?audience=family", "/content/learn/lessons/one", "/content/learn/cards", "/content/learn/daily")) {
            assertEquals(path, "Authorization: Bearer disposable-test-token", receivedAuthorization(path, "disposable-test-token"))
        }
    }

    @Test fun publicAndAuthEndpointsDoNotReceiveTheMemberToken() {
        for (path in listOf("/auth/login", "/auth/refresh", "/content/prayers", "/content/learning", "/health")) {
            assertNull(path, receivedAuthorization(path, "disposable-test-token"))
        }
        assertNull(receivedAuthorization("/content/learn/cards", null))
    }
}
