package com.example.teethree.data

import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class PromptSuggestionStreamTest {
    /** A request as the host received it: on which socket, its id and its payload. */
    private data class Received(val socket: Int, val id: String, val tag: String, val payload: JsonObject)

    @Test
    fun theOpenThreadsSuggestionFollowsTheThreadTheSettingAndTheSession() = runBlocking {
        val server = MockWebServer()
        val sockets = AtomicInteger()
        val firstSocket = AtomicReference<WebSocket?>()
        val configStream = AtomicReference<Pair<WebSocket, String>?>()
        val received = Collections.synchronizedList(mutableListOf<Received>())
        val interrupted = Collections.synchronizedList(mutableListOf<Pair<Int, String>>())
        val config =
            """{"environment":{"environmentId":"environment","label":"Fixture"},"providers":[],"settings":{"promptSuggestionsEnabled":true}}"""
        val row =
            """{"id":"thread","projectId":"project","title":"Fixture thread","status":"idle","latestRunId":"r1","modelSelection":{"instanceId":"codex","model":"gpt"},"updatedAt":"2026-12-20T00:00:00Z"}"""
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    when {
                        request.path == "/.well-known/t3/environment" ->
                            MockResponse().setBody("""{"environmentId":"environment","label":"Fixture"}""")
                        request.path == "/api/auth/session" ->
                            MockResponse()
                                .setBody(
                                    """{"authenticated":true,"permissions":["orchestration:read","orchestration:operate"]}"""
                                )
                        request.path == "/api/auth/websocket-ticket/rpc" ->
                            MockResponse().setBody("""{"ticket":"fixture"}""")
                        request.path?.startsWith("/ws?") == true -> {
                            val socket = sockets.incrementAndGet()
                            MockResponse()
                                .withWebSocketUpgrade(
                                    object : WebSocketListener() {
                                        override fun onMessage(webSocket: WebSocket, text: String) {
                                            val frame = Json.parseToJsonElement(text).jsonObject
                                            if (frame.string("_tag") == "Interrupt") {
                                                interrupted += socket to frame.string("requestId")
                                                return
                                            }
                                            if (frame.string("_tag") != "Request") return
                                            val id = frame.string("id")
                                            val tag = frame.string("tag")
                                            received += Received(socket, id, tag, frame.obj("payload"))
                                            fun chunk(vararg values: String) =
                                                webSocket.send(
                                                    """{"_tag":"Chunk","requestId":"$id","values":[${values.joinToString(",")}]}"""
                                                )
                                            when (tag) {
                                                "subscribeServerConfig" -> {
                                                    configStream.set(webSocket to id)
                                                    chunk("""{"version":1,"type":"snapshot","config":$config}""")
                                                }
                                                "orchestration.subscribeShell" -> {
                                                    if (socket == 1) firstSocket.set(webSocket)
                                                    chunk(
                                                        """{"kind":"snapshot","snapshot":{"schemaVersion":1,"snapshotSequence":5,"projects":[{"id":"project","title":"Fixture","workspaceRoot":"/fixture"}],"threads":[$row],"archivedThreads":[]}}""",
                                                        """{"kind":"synchronized"}""",
                                                    )
                                                }
                                                "orchestration.subscribeThread" ->
                                                    chunk(
                                                        """{"kind":"snapshot","snapshotSequence":20,"projection":{"thread":{"id":"thread"},"runs":[],"attempts":[],"runtimeRequests":[],"turnItems":[],"visibleTurnItems":[]}}""",
                                                        """{"kind":"synchronized"}""",
                                                    )
                                                "orchestration.subscribePromptSuggestion" ->
                                                    chunk("null", """{"runId":"r1","text":"Run the tests $socket"}""")
                                                else ->
                                                    webSocket.send(
                                                        """{"_tag":"Exit","requestId":"$id","exit":{"_tag":"Success","value":{"threads":[]}}}"""
                                                    )
                                            }
                                        }
                                    }
                                )
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
            }
        server.start()
        val http = OkHttpClient()
        val repository = T3Repository(this, http)
        fun suggestionRequests() = received.toList().filter { it.tag == "orchestration.subscribePromptSuggestion" }
        fun pushSettings(enabled: Boolean) {
            val (socket, id) = configStream.get()!!
            socket.send(
                """{"_tag":"Chunk","requestId":"$id","values":[{"version":1,"type":"settingsUpdated","payload":{"settings":{"promptSuggestionsEnabled":$enabled}}}]}"""
            )
        }
        suspend fun awaitInterrupt(socket: Int, id: String) {
            while ((socket to id) !in interrupted.toList()) delay(20)
        }
        try {
            withTimeout(20_000) {
                repository.connect(
                    SavedConnection(
                        "saved",
                        server.url("/").toString().trimEnd('/'),
                        "private",
                        emptySet(),
                        Long.MAX_VALUE,
                        environmentId = "environment",
                    )
                )
                repository.state.first { it.shellReady && it.serverConfig != null }
                repository.selectThread("thread")
                repository.state.first { it.promptSuggestion?.text == "Run the tests 1" }
                val first = suggestionRequests().single()
                assertEquals("thread", first.payload.string("threadId"))
                assertEquals(PromptSuggestion("thread", "r1", "Run the tests 1"), repository.state.value.promptSuggestion)

                // Turned off on the desktop: the stream stops and the suggestion goes.
                pushSettings(false)
                repository.state.first { it.promptSuggestion == null }
                awaitInterrupt(1, first.id)
                // And back on: it is asked for again.
                pushSettings(true)
                repository.state.first { it.promptSuggestion?.text == "Run the tests 1" }
                assertEquals(2, suggestionRequests().size)

                // A new session asks again.
                firstSocket.get()!!.close(1001, "Restarting")
                repository.state.first { it.connectionStatus == ConnectionStatus.Reconnecting }
                repository.retryNow()
                repository.state.first {
                    it.connectionStatus == ConnectionStatus.Connected &&
                        it.promptSuggestion?.text == "Run the tests 2"
                }
                val resumed = suggestionRequests().last()
                assertEquals(2, resumed.socket)

                // Leaving the thread stops its stream.
                repository.selectThread(null)
                repository.state.first { it.promptSuggestion == null }
                awaitInterrupt(2, resumed.id)
                assertEquals(3, suggestionRequests().size)
            }
        } finally {
            repository.disconnect()
            server.shutdown()
            http.dispatcher.executorService.shutdown()
            http.connectionPool.evictAll()
        }
    }
}
