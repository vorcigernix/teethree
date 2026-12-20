package com.example.teethree.data.auth

import com.example.teethree.data.EnvironmentHttpException
import com.example.teethree.data.SavedConnection
import com.example.teethree.data.effectiveHttpBaseUrl
import com.example.teethree.data.effectiveWsBaseUrl
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class EnvironmentAuthorization(
    private val relay: T3ConnectClient,
    private val beforeHttpAccess: suspend (String) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val directVerifier: DirectEnvironmentVerifier =
        DirectEnvironmentVerifier(relay.http, beforeHttpAccess, now),
) {
    private data class Cached(val identity: CloudIdentity, val connection: SavedConnection)

    /**
     * The newest token of a direct pairing this phone renewed, and the tokens that led to it. The
     * saved pairing keeps its first token: the host renews any token of a live session, so the
     * newest one only needs to stay in memory.
     */
    private class Renewed(
        val first: String,
        val later: List<String>,
        val accessToken: String,
        val expiresAt: Long,
        val scopes: Set<String>,
    ) {
        fun holds(token: String) = token == accessToken || token == first || token in later

        fun applyTo(connection: SavedConnection) =
            connection.copy(accessToken = accessToken, expiresAt = expiresAt, scopes = scopes)
    }

    private val lock = Mutex()
    private val cached = LinkedHashMap<String, Cached>()
    private val renewed = LinkedHashMap<String, Renewed>()
    private val renewalLocks = HashMap<String, Mutex>()

    suspend fun clear() {
        lock.withLock { cached.clear() }
        synchronized(renewed) { renewed.clear() }
        directVerifier.clear()
    }

    /**
     * Proves this phone's key when it pairs with a host that renews key-bound sessions, or null
     * when it can't sign. The proof is made before the one-time code is sent, so a phone that can't
     * sign still has the code to pair with a plain token.
     */
    internal fun pairingProof(tokenUrl: String): String? =
        try {
            relay.signer.proof("POST", tokenUrl)
        } catch (error: Exception) {
            null
        }

    suspend fun prepare(
        connection: SavedConnection,
        forceDirectVerification: Boolean = false,
    ): SavedConnection {
        if (connection.cloudAccountId == null) {
            directVerifier.verify(connection, force = forceDirectVerification)
            return if (connection.tokenType == "DPoP") renewDirect(connection) else connection
        }
        val identity = relay.awaitIdentity()
        if (identity.accountId != connection.cloudAccountId)
            throw IOException("Sign in to the T3 Connect account that owns this environment.")
        val environmentId =
            connection.environmentId
                ?: throw IOException("This T3 Connect environment must be added again.")
        return lock.withLock {
            relay.assertIdentity(identity)
            cached[connection.id]
                ?.takeIf {
                    it.identity == identity && it.connection.expiresAt > now() + 60_000
                }
                ?.let {
                    return@withLock prepareTransport(
                        it.connection,
                        connection,
                        forceDirectVerification,
                    )
                }
            val bootstrap = relay.bootstrap(environmentId)
            relay.assertIdentity(identity)
            beforeHttpAccess(bootstrap.endpoint.httpBaseUrl)
            val descriptor =
                relay.http
                    .cloudJson(
                        Request.Builder()
                            .url(
                                endpointUrl(
                                    bootstrap.endpoint.httpBaseUrl,
                                    "/.well-known/t3/environment",
                                )
                            )
                            .get()
                            .build()
                    )
                    .requiredObject()
            if (descriptor.requiredString("environmentId") != environmentId)
                throw IOException(
                    "T3 Connect reached a different environment. Reconnect from the environment list."
                )
            relay.assertIdentity(identity)
            val target = endpointUrl(bootstrap.endpoint.httpBaseUrl, "/oauth/token")
            val body =
                FormBody.Builder()
                    .add("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
                    .add("subject_token", bootstrap.credential)
                    .add(
                        "subject_token_type",
                        "urn:t3:params:oauth:token-type:environment-bootstrap",
                    )
                    .add("requested_token_type", "urn:ietf:params:oauth:token-type:access_token")
                    .add("client_label", "teethree Android")
                    .add("client_device_type", "mobile")
                    .add("client_os", "Android")
                    .build()
            val response =
                try {
                    relay.http
                        .cloudJson(
                            Request.Builder()
                                .url(target)
                                .post(body)
                                .header("DPoP", relay.signer.proof("POST", target.toString()))
                                .build()
                        )
                        .requiredObject()
                } catch (error: CloudHttpException) {
                    if (error.reason != ConnectApprovalPending) throw error
                    throw ConnectApprovalPendingException(
                        host = descriptor.optionalString("label") ?: "the host",
                        code = connectDeviceVerificationCode(relay.signer.thumbprint),
                    )
                }
            relay.assertIdentity(identity)
            if (response.requiredString("token_type") != "DPoP") invalidCloudResponse()
            val prepared =
                connection.copy(
                    baseUrl = bootstrap.endpoint.httpBaseUrl,
                    wsBaseUrl = bootstrap.endpoint.wsBaseUrl,
                    accessToken = response.requiredString("access_token"),
                    tokenType = "DPoP",
                    scopes =
                        response
                            .optionalString("scope")
                            .orEmpty()
                            .split(Regex("\\s+"))
                            .filter(String::isNotEmpty)
                            .toSet(),
                    expiresAt =
                        now() +
                            response.positiveLong("expires_in").coerceAtMost(315_360_000) * 1_000,
                    label = descriptor.requiredString("label"),
                    connectionMethod = "relay",
                    selectedTransport = null,
                )
            cached[connection.id] = Cached(identity, prepared)
            while (cached.size > 64) cached.remove(cached.keys.first())
            prepareTransport(prepared, connection, forceDirectVerification)
        }
    }

    /**
     * A key-bound direct pairing lasts an hour at a time. Within a minute of the end, it trades
     * its token for a fresh one at the host, which also keeps the 30-day session going. Requests
     * for the same pairing share one renewal without waiting on other hosts.
     */
    private suspend fun renewDirect(connection: SavedConnection): SavedConnection {
        val gate = synchronized(renewalLocks) { renewalLocks.getOrPut(connection.id) { Mutex() } }
        return gate.withLock {
            val known =
                synchronized(renewed) { renewed[connection.id] }
                    ?.takeIf { it.holds(connection.accessToken) }
            val current = known?.applyTo(connection) ?: connection
            if (current.expiresAt - 60_000 > now()) return@withLock current
            val base = connection.effectiveHttpBaseUrl
            beforeHttpAccess(base)
            val response = directRenewal(endpointUrl(base, "/oauth/token"), current.accessToken)
            val next =
                Renewed(
                    first = known?.first ?: connection.accessToken,
                    later =
                        (known?.later.orEmpty() + current.accessToken)
                            .distinct()
                            .filter { it != (known?.first ?: connection.accessToken) }
                            .takeLast(64),
                    accessToken = response.requiredString("access_token"),
                    expiresAt =
                        now() +
                            response.positiveLong("expires_in").coerceAtMost(315_360_000) * 1_000,
                    scopes =
                        response
                            .optionalString("scope")
                            ?.split(Regex("\\s+"))
                            ?.filter(String::isNotEmpty)
                            ?.toSet()
                            ?: current.scopes,
                )
            synchronized(renewed) {
                renewed[connection.id] = next
                while (renewed.size > 64) renewed.remove(renewed.keys.first())
            }
            next.applyTo(connection)
        }
    }

    private suspend fun directRenewal(target: okhttp3.HttpUrl, accessToken: String): JsonObject {
        val body =
            FormBody.Builder()
                .add("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
                .add("subject_token", accessToken)
                .add("subject_token_type", "urn:ietf:params:oauth:token-type:access_token")
                .add("requested_token_type", "urn:ietf:params:oauth:token-type:access_token")
                .build()
        val response =
            try {
                relay.http
                    .cloudJson(
                        Request.Builder()
                            .url(target)
                            .post(body)
                            .header("DPoP", relay.signer.proof("POST", target.toString()))
                            .build()
                    )
                    .requiredObject()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CloudHttpException) {
                throw when {
                    // A refused proof isn't a lost pairing: the clock or the network path is off.
                    error.dpopFailureReason == "time_window" ->
                        IOException(
                            "This phone's clock is out of sync, so the environment refused to renew its pairing. Enable automatic date and time."
                        )
                    error.dpopFailureReason != null ->
                        IOException("The environment refused this phone's renewal proof.")
                    error.status in 400..499 ->
                        EnvironmentHttpException(
                            401,
                            "This pairing has ended. Pair with the environment again.",
                        )
                    else ->
                        EnvironmentHttpException(
                            error.status,
                            "The environment could not renew this pairing (HTTP ${error.status}).",
                        )
                }
            } catch (error: IOException) {
                throw IOException("Could not reach the environment to renew this pairing.")
            }
        if (response.optionalString("token_type") != "DPoP")
            throw IOException("The environment returned an invalid access token.")
        return response
    }

    private suspend fun prepareTransport(
        canonical: SavedConnection,
        requested: SavedConnection,
        force: Boolean,
    ): SavedConnection {
        val prepared =
            canonical.copy(
                selectedTransport = requested.selectedTransport,
                learnedRoutes = requested.learnedRoutes,
                connectionMethod =
                    if (requested.selectedTransport == null) canonical.connectionMethod
                    else "direct",
            )
        if (prepared.selectedTransport != null) directVerifier.verify(prepared, force)
        return prepared
    }

    suspend fun authorize(connection: SavedConnection, request: Request): Request {
        if (!sameEndpoint(connection.effectiveHttpBaseUrl, request.url))
            throw IOException("Authorization cannot be sent outside the connected environment.")
        val prepared = prepare(connection)
        if (!sameEndpoint(prepared.effectiveHttpBaseUrl, request.url))
            throw IOException("The environment address changed. Reconnect and try again.")
        if (prepared.accessToken.isBlank())
            throw IOException("This environment must be paired again.")
        return request
            .newBuilder()
            .removeHeader("Authorization")
            .removeHeader("DPoP")
            .apply {
                when (prepared.tokenType) {
                    "Bearer" -> header("Authorization", "Bearer ${prepared.accessToken}")
                    "DPoP" -> {
                        header("Authorization", "DPoP ${prepared.accessToken}")
                        header(
                            "DPoP",
                            relay.signer.proof(
                                request.method,
                                request.url.toString(),
                                prepared.accessToken,
                            ),
                        )
                    }
                    else ->
                        throw IOException(
                            "This environment uses an unsupported authorization type."
                        )
                }
            }
            .build()
    }

    fun socketUrl(
        connection: SavedConnection,
        ticket: String,
        path: String = "/ws",
        use: String = "rpc",
    ): String {
        require(use in setOf("rpc", "media") && ticket.isNotBlank()) {
            "Invalid environment socket ticket."
        }
        val base =
            if (path == "/ws" && connection.effectiveWsBaseUrl != null) {
                val url =
                    connection.effectiveWsBaseUrl!!
                        .replaceFirst("wss://", "https://")
                        .replaceFirst("ws://", "http://")
                        .toHttpUrlOrNull()
                        ?: throw IOException("The environment socket address is invalid.")
                require(
                    url.username.isEmpty() &&
                        url.password.isEmpty() &&
                        url.query == null &&
                        url.fragment == null
                ) {
                    "The environment socket address is invalid."
                }
                if (url.encodedPath == "/") url.newBuilder().encodedPath("/ws").build() else url
            } else endpointUrl(connection.effectiveHttpBaseUrl, path)
        val target = base.newBuilder().addQueryParameter("wsTicket", ticket)
        if (use == "rpc") {
            target.addQueryParameter("orchestrationProtocol", "2")
            if (connection.tokenType == "DPoP")
                target.addQueryParameter("dpop", relay.signer.proof("GET", base.toString(), ticket))
        }
        target
            .addQueryParameter("clientSurface", "mobile")
            .addQueryParameter("clientOs", "android")
            .addQueryParameter("clientDeviceType", "phone")
            .addQueryParameter("connectionMethod", connection.connectionMethod)
        return target
            .build()
            .toString()
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
    }

    suspend fun renew(connection: SavedConnection) {
        if (connection.cloudAccountId == null && connection.tokenType != "DPoP") return
        var expiry = prepare(connection).expiresAt
        while (currentCoroutineContext().isActive) {
            delay((expiry - now() - 60_000).coerceAtLeast(5_000))
            val renewed =
                try {
                    prepare(connection)
                } catch (error: IOException) {
                    if (error is CloudHttpException && error.status in setOf(401, 403, 404))
                        throw error
                    if (error is EnvironmentHttpException && error.status in 400..499) throw error
                    if (now() >= expiry) throw error
                    delay(5_000)
                    continue
                }
            if (connection.selectedTransport == null && renewed.baseUrl != connection.baseUrl)
                throw IOException(
                    "The environment address changed. Reconnect to use its new address."
                )
            expiry = renewed.expiresAt
        }
    }

    suspend fun linkLocal(connection: SavedConnection, liveActivitiesEnabled: Boolean = false) {
        require(connection.tokenType in setOf("Bearer", "DPoP") && connection.cloudAccountId == null) {
            "Link an environment using its directly paired connection."
        }
        require("relay:write" in connection.scopes) {
            "This connection needs relay:write permission to enable T3 Connect."
        }
        val identity = relay.identity()
        beforeHttpAccess(connection.baseUrl)
        val descriptor =
            relay.http
                .cloudJson(
                    Request.Builder()
                        .url(endpointUrl(connection.baseUrl, "/.well-known/t3/environment"))
                        .get()
                        .build()
                )
                .requiredObject()
        val expectedId = connection.environmentId ?: descriptor.requiredString("environmentId")
        if (descriptor.requiredString("environmentId") != expectedId) invalidCloudResponse()
        val capabilities =
            kotlinx.serialization.json.buildJsonObject {
                put("notificationsEnabled", kotlinx.serialization.json.JsonPrimitive(true))
                put(
                    "liveActivitiesEnabled",
                    kotlinx.serialization.json.JsonPrimitive(liveActivitiesEnabled),
                )
                put("managedTunnelsEnabled", kotlinx.serialization.json.JsonPrimitive(true))
            }
        val challenge =
            relay
                .request("POST", "/v1/client/environment-link-challenges", capabilities)
                .requiredObject()
        relay.assertIdentity(identity)
        val origin = connection.baseUrl.toHttpUrlOrNull() ?: invalidCloudResponse()
        val proofPayload =
            kotlinx.serialization.json.buildJsonObject {
                put("challenge", challenge["challenge"] ?: invalidCloudResponse())
                put("relayIssuer", kotlinx.serialization.json.JsonPrimitive(relay.config.relayUrl))
                put(
                    "endpoint",
                    kotlinx.serialization.json.buildJsonObject {
                        put(
                            "httpBaseUrl",
                            kotlinx.serialization.json.JsonPrimitive(connection.baseUrl),
                        )
                        put(
                            "wsBaseUrl",
                            kotlinx.serialization.json.JsonPrimitive(
                                connection.wsBaseUrl
                                    ?: endpointUrl(connection.baseUrl, "/ws")
                                        .toString()
                                        .replaceFirst("http", "ws")
                            ),
                        )
                        put(
                            "providerKind",
                            kotlinx.serialization.json.JsonPrimitive("cloudflare_tunnel"),
                        )
                    },
                )
                put(
                    "origin",
                    kotlinx.serialization.json.buildJsonObject {
                        put("localHttpHost", kotlinx.serialization.json.JsonPrimitive("127.0.0.1"))
                        put("localHttpPort", kotlinx.serialization.json.JsonPrimitive(origin.port))
                    },
                )
            }
        val proof = environmentJson(connection, "/api/connect/link-proof", proofPayload)
        relay.assertIdentity(identity)
        val link =
            relay
                .request(
                    "POST",
                    "/v1/client/environment-links",
                    JsonObject(capabilities + ("proof" to proof)),
                )
                .requiredObject()
        relay.assertIdentity(identity)
        if (
            link.requiredString("environmentId") != expectedId ||
                link.requiredString("cloudUserId") != identity.accountId ||
                parseCloudEndpoint(link["endpoint"]).providerKind != "cloudflare_tunnel" ||
                link.requiredString("relayIssuer") != relay.config.relayUrl
        )
            invalidCloudResponse()
        environmentJson(
            connection,
            "/api/connect/relay-config",
            JsonObject(
                mapOf(
                    "relayUrl" to kotlinx.serialization.json.JsonPrimitive(relay.config.relayUrl),
                    "relayIssuer" to (link["relayIssuer"] ?: invalidCloudResponse()),
                    "cloudUserId" to (link["cloudUserId"] ?: invalidCloudResponse()),
                    "environmentCredential" to
                        (link["environmentCredential"] ?: invalidCloudResponse()),
                    "cloudMintPublicKey" to (link["cloudMintPublicKey"] ?: invalidCloudResponse()),
                    "endpointRuntime" to (link["endpointRuntime"] ?: invalidCloudResponse()),
                )
            ),
        )
        relay.assertIdentity(identity)
    }

    private suspend fun environmentJson(
        connection: SavedConnection,
        path: String,
        payload: JsonObject,
    ): kotlinx.serialization.json.JsonElement {
        val request =
            Request.Builder()
                .url(endpointUrl(connection.baseUrl, path))
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
        return relay.http.cloudJson(authorize(connection, request))
    }
}
