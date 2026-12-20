package com.example.teethree.data

import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectResumeTest {
    @Test
    fun theConfigDigestIsTheHostsOwn() {
        // Computed with T3 Code's serverConfigSnapshotDigest and canonicalJsonDigest in Node.
        val config =
            json(
                """{"environment":{"environmentId":"env-1","label":"Studio Mac"},"cwd":"/Users/me","keybindingsConfigPath":"/k.json","keybindings":[],"issues":[],"availableEditors":["vscode"],"observability":{},"serverTime":"2026-12-20T10:00:00.000Z","lastEventLoopStall":{"ms":12},"usageLimitSources":[{"id":"x"}],"environmentThemes":[],"hostPressure":{"level":"high"},"settings":{"zeta":1,"alpha":{"b":2,"a":[3,"ž"]},"promptSuggestionsEnabled":false},"providers":[{"instanceId":"codex","driver":"codex","checkedAt":"2026-12-20T09:59:00.000Z","loadedCatalogDigest":"abc","slashCommands":[{"name":"review"}],"skills":[],"usageLimits":{"checkedAt":"2026-12-20T09:58:00.000Z","windows":[{"usedPercent":42}]},"versionAdvisory":null,"models":[{"slug":"gpt","name":"GPT \"5\""}]},{"instanceId":"claude","catalogDigest":"d1","slashCommands":[{"name":"x"}],"skills":[{"name":"y"}],"versionAdvisory":{"checkedAt":"t","latest":"2.0"}}]}"""
            )
        assertEquals("6c443c4ac9a6f039", serverConfigDigest(config))
        assertEquals(
            "93281021889ee39e",
            canonicalJsonDigest(
                json(
                    "{\"é\":\"a\u2028b\\u0001\\\"\\\\\\ud83d\\ude00\\ud800\",\"n\":[1,2.5,-0.001,1e+21,true,null]}"
                )
            ),
        )
        assertEquals(
            "8e2b418583d899c5",
            canonicalJsonDigest(kotlinx.serialization.json.JsonPrimitive("")),
        )
        // Clocks and check times move on every connect without changing the digest.
        val later =
            json(
                config.toString()
                    .replace("2026-12-20T09:59:00.000Z", "2026-12-21T00:00:00.000Z")
                    .replace("2026-12-20T10:00:00.000Z", "2026-12-21T00:00:01.000Z")
            )
        assertEquals(serverConfigDigest(config), serverConfigDigest(later))
        val changed = json(config.toString().replace("\"zeta\":1", "\"zeta\":2"))
        assertFalse(serverConfigDigest(config) == serverConfigDigest(changed))
    }

    @Test
    fun anUnchangedConfigKeepsWhatThePhoneHoldsWithTheNewCheckTimes() {
        val held =
            json(
                """{"environment":{"environmentId":"env"},"providers":[{"instanceId":"codex","checkedAt":"old","usageLimits":{"checkedAt":"old","windows":[]}},{"instanceId":"claude","checkedAt":"old"}],"usageLimitSources":[{"id":"s"}]}"""
            )
        val merged =
            mergeServerConfig(
                held,
                json(
                    """{"version":1,"type":"snapshotUnchanged","serverTime":"now","providerCheckStamps":[{"instanceId":"codex","checkedAt":"new","usageLimitsCheckedAt":"newer"}]}"""
                ),
            )!!
        val codex = merged.array("providers")[0].jsonObject
        assertEquals("new", codex.string("checkedAt"))
        assertEquals("newer", codex.obj("usageLimits").string("checkedAt"))
        assertEquals("old", merged.array("providers")[1].jsonObject.string("checkedAt"))
        assertEquals("now", merged.string("serverTime"))
        assertEquals("env", merged.obj("environment").string("environmentId"))
        assertEquals(1, merged.array("usageLimitSources").size)
        assertNull(mergeServerConfig(null, json("""{"version":1,"type":"snapshotUnchanged"}""")))
    }

    @Test
    fun aPatchReplacesOnlyTheKeysItNames() {
        val row = json("""{"id":"t","title":"Old","status":"idle","handoff":{"state":"pending"}}""")
        val patched = patchedShellRow(row, json("""{"id":"other","title":"New","handoff":null}"""))
        assertEquals("t", patched.string("id"))
        assertEquals("New", patched.string("title"))
        assertEquals("idle", patched.string("status"))
        assertEquals(kotlinx.serialization.json.JsonNull, patched["handoff"])
    }

    @Test
    fun aReconnectResumesTheShellTheOpenThreadAndTheSettings() = runBlocking {
        val server = MockWebServer()
        val sockets = AtomicInteger()
        val firstSocket = AtomicReference<WebSocket?>()
        val requests = Collections.synchronizedList(mutableListOf<Pair<Int, JsonObject>>())
        val config =
            """{"environment":{"environmentId":"environment","label":"Fixture"},"providers":[{"instanceId":"codex","displayName":"Codex","checkedAt":"first","models":[]}]}"""
        val row =
            """{"id":"thread","projectId":"project","title":"Fixture thread","status":"idle","modelSelection":{"instanceId":"codex","model":"gpt"},"updatedAt":"2026-12-20T00:00:00Z"}"""
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    when {
                        request.path == "/.well-known/t3/environment" ->
                            MockResponse()
                                .setBody("""{"environmentId":"environment","label":"Fixture"}""")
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
                                            if (frame.string("_tag") != "Request") return
                                            val id = frame.string("id")
                                            requests += socket to frame
                                            fun chunk(vararg values: String) =
                                                webSocket.send(
                                                    """{"_tag":"Chunk","requestId":"$id","values":[${values.joinToString(",")}]}"""
                                                )
                                            when (frame.string("tag")) {
                                                "subscribeServerConfig" ->
                                                    if (socket == 1)
                                                        chunk("""{"version":1,"type":"snapshot","config":$config}""")
                                                    else
                                                        chunk(
                                                            """{"version":1,"type":"snapshotUnchanged","serverTime":"second","providerCheckStamps":[{"instanceId":"codex","checkedAt":"second"}]}"""
                                                        )
                                                "orchestration.subscribeShell" ->
                                                    if (socket == 1) {
                                                        firstSocket.set(webSocket)
                                                        chunk(
                                                            """{"kind":"snapshot","snapshot":{"schemaVersion":1,"snapshotSequence":5,"projects":[{"id":"project","title":"Fixture","workspaceRoot":"/fixture"}],"threads":[$row],"archivedThreads":[]}}""",
                                                            """{"kind":"synchronized"}""",
                                                        )
                                                        chunk(
                                                            """{"kind":"thread.patched","sequence":6,"location":"active","threadId":"thread","patch":{"title":"Renamed"}}""",
                                                            """{"kind":"thread.patched","sequence":4,"location":"active","threadId":"thread","patch":{"title":"Stale"}}""",
                                                            """{"kind":"cursor","sequence":9}""",
                                                        )
                                                    } else
                                                        chunk(
                                                            """{"kind":"thread.updated","sequence":10,"location":"active","thread":${row.replace("Fixture thread", "Renamed again")}}""",
                                                            """{"kind":"synchronized","throughSequence":10}""",
                                                        )
                                                "orchestration.subscribeThread" ->
                                                    if (socket == 1)
                                                        chunk(
                                                            """{"kind":"snapshot","snapshotSequence":20,"projection":{"thread":{"id":"thread"},"runs":[],"attempts":[],"runtimeRequests":[],"turnItems":[],"visibleTurnItems":[]}}""",
                                                            """{"kind":"synchronized"}""",
                                                            turnItem(21, "Hello"),
                                                        )
                                                    else
                                                        chunk(turnItem(22, "Hello world"), """{"kind":"synchronized"}""")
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
                repository.state.first { state ->
                    state.shellReady && state.threads.any { it.title == "Renamed" }
                }
                repository.selectThread("thread")
                repository.state.first { state ->
                    !state.threadLoading && state.timeline.any { it.text == "Hello" }
                }
                val heldConfig = repository.state.value.serverConfig!!

                firstSocket.get()!!.close(1001, "Restarting")
                repository.state.first { it.connectionStatus == ConnectionStatus.Reconnecting }
                repository.retryNow()
                val resumed =
                    repository.state.first { state ->
                        state.connectionStatus == ConnectionStatus.Connected &&
                            state.shellReady &&
                            !state.threadLoading &&
                            state.threads.any { it.title == "Renamed again" } &&
                            state.timeline.any { it.text == "Hello world" }
                    }
                assertEquals("second", resumed.serverConfig!!.string("serverTime"))
                assertEquals(
                    "second",
                    resumed.serverConfig!!.array("providers")[0].jsonObject.string("checkedAt"),
                )
                assertEquals("Codex", resumed.providers.single().displayName)

                fun payload(socket: Int, tag: String) =
                    requests.toList().first { (at, frame) -> at == socket && frame.string("tag") == tag }
                        .second
                        .obj("payload")
                val firstShell = payload(1, "orchestration.subscribeShell")
                assertFalse(firstShell.containsKey("afterSequence"))
                assertTrue(firstShell.bool("acceptShellDeltas"))
                assertTrue(firstShell.bool("requestCompletionMarker"))
                assertEquals(9L, payload(2, "orchestration.subscribeShell").long("afterSequence", -1))
                assertFalse(payload(1, "orchestration.subscribeThread").containsKey("afterSequence"))
                assertEquals(21L, payload(2, "orchestration.subscribeThread").long("afterSequence", -1))
                assertFalse(payload(1, "subscribeServerConfig").containsKey("knownConfigDigest"))
                assertEquals(
                    serverConfigDigest(heldConfig),
                    payload(2, "subscribeServerConfig").string("knownConfigDigest"),
                )
            }
        } finally {
            repository.disconnect()
            server.shutdown()
            http.dispatcher.executorService.shutdown()
            http.connectionPool.evictAll()
        }
    }

    private fun turnItem(sequence: Int, text: String) =
        """{"kind":"event","sequence":$sequence,"event":{"type":"turn-item.updated","payload":{"id":"reply","type":"assistant_message","threadId":"thread","runId":"run","ordinal":1,"text":"$text","streaming":false}}}"""

    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject
}
