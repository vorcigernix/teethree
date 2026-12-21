package com.example.teethree.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

@Composable
fun ConnectionScreen(
    loading: Boolean,
    error: String?,
    onConnect: (url: String, code: String) -> Unit,
    onBack: (() -> Unit)? = null,
    initialUrl: String = "",
    initialCode: String = "",
    onT3Connect: (() -> Unit)? = null,
) {
    var url by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    var code by rememberSaveable(initialCode) { mutableStateOf(initialCode) }
    val canConnect = url.isNotBlank() && !loading
    // App errors also go to a snackbar and are cleared when it times out. This screen has no
    // snackbar, so keep the last one in view until the user changes something or tries again;
    // otherwise a failed connect looks like nothing happened.
    var shownError by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(error) { if (error != null) shownError = error }
    // Android 17 blocks local-network sockets until the user allows it. Ask right when they tap
    // Connect for a local address, then carry on either way: a refusal gets a clear error.
    val context = androidx.compose.ui.platform.LocalContext.current
    var waitingForPermission by remember { mutableStateOf<Pair<String, String>?>(null) }
    val permission =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
        ) {
            waitingForPermission?.let { (u, c) -> onConnect(u, c) }
            waitingForPermission = null
        }
    fun connect() {
        shownError = null
        val target = url.trim() to code.trim()
        if (
            android.os.Build.VERSION.SDK_INT >= 37 &&
                !com.example.teethree.localNetworkPermissionGranted(context) &&
                com.example.teethree.looksLikeLocalNetwork(target.first)
        ) {
            waitingForPermission = target
            permission.launch(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else onConnect(target.first, target.second)
    }
    val colors = MaterialTheme.colorScheme
    val stage = rememberAmbientStage()
    CompositionLocalProvider(LocalAmbientStage provides stage) {
        Box(Modifier.fillMaxSize()) {
            // The hero's light falls on the screen itself, behind the bar and the form, so it is
            // drawn by a backdrop under everything rather than by the scrolling column.
            AmbientBackdrop(stage, colors.surface, Modifier.matchParentSize())
            Scaffold(
                modifier = Modifier.imePadding(),
                containerColor = Color.Transparent,
                contentColor = colors.onSurface,
                topBar = {
                    KitTopBar(
                        "Connect workspace",
                        onBack = onBack,
                        navigationIcon = Icons.Default.Close,
                        navigationDescription = "Close",
                    )
                },
            ) { insets ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
                    val viewport = maxHeight
                    // The whole width scrolls, so a swipe in the side margins of a wide screen works too.
                    Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        // At least a screen tall, so the connect button rests at the bottom until
                        // the keyboard or a long error pushes it down the scroll.
                        Column(
                            Modifier.widthIn(max = 600.dp)
                                .fillMaxWidth()
                                .heightIn(min = viewport)
                                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            LocalNetworkPermissionCard()
                            PairHero(loading, onT3Connect)
                            if (onT3Connect != null) OrDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                PairField(
                                    "Server URL or pairing link",
                                    hint = "Local network, Tailnet, and public server addresses are supported.",
                                ) {
                                    KitTextField(
                                        value = url,
                                        onValueChange = {
                                            url = it
                                            shownError = null
                                        },
                                        placeholder = "https://devbox.ts.net or pairing link",
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        icon = Icons.Outlined.Link,
                                        mono = true,
                                        enabled = !loading,
                                        keyboardOptions =
                                            KeyboardOptions(
                                                capitalization = KeyboardCapitalization.None,
                                                autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Uri,
                                                imeAction = ImeAction.Next,
                                            ),
                                    )
                                }
                                PairField("Pairing code (optional)") {
                                    KitTextField(
                                        value = code,
                                        onValueChange = {
                                            code = it
                                            shownError = null
                                        },
                                        placeholder = "Leave empty if link includes code",
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        icon = Icons.Outlined.Key,
                                        enabled = !loading,
                                        keyboardOptions =
                                            KeyboardOptions(
                                                capitalization = KeyboardCapitalization.None,
                                                autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done,
                                            ),
                                        keyboardActions = KeyboardActions(onDone = { if (canConnect) connect() }),
                                    )
                                }
                            }
                            shownError?.let { error ->
                                Text(
                                    error,
                                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = kitText(13f).copy(lineHeight = 1.4.em),
                                    color = dangerInk(),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Column(
                                Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ConnectButton(
                                    if (loading) "Connecting…" else "Connect to workspace",
                                    enabled = canConnect,
                                    onClick = ::connect,
                                )
                                Text(
                                    "Your agents and files stay on the server you connect to.",
                                    style = kitText(12f),
                                    color = colors.outline,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The pairing hero's resin: violet, a beat apart from the live step's so the two never move in step. */
private val PairResin = Auro.Violet.copy(phase = 17.6f)

/**
 * The way in, on lit resin: what to do on the server, and T3 Connect when the app offers it. The
 * design also puts Scan QR here; the app cannot scan codes yet, so it is left out.
 */
@Composable
private fun PairHero(loading: Boolean, onT3Connect: (() -> Unit)?) {
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier.fillMaxWidth()
            .auroFlow(
                PairResin, cornerRadius = 32.dp,
                ambient = AmbientGlow(.72f, spread = .56f),
                shadowAlpha = .4f, shadowBlur = 30.dp, shadowOffset = 14.dp,
            )
            .border(1.dp, Color(0x387BCBFF), shape)
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(42.dp)
                .clip(CircleShape)
                .background(Color(0x9908071A))
                .border(1.dp, Color.White.copy(alpha = .18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AgentMark(22.dp, tint = Color(0xFF9FE9F5))
        }
        Text(
            "Bring your workspace with you",
            style = kitText(23f, FontWeight.SemiBold, tracking = -.4f).copy(lineHeight = 1.15.em),
            color = Color.White,
        )
        Text(
            if (onT3Connect != null)
                "Open Connections on your T3 Code server, copy its pairing link, or sign in with T3 Connect."
            else
                "Open Connections on your T3 Code server, then copy its pairing link or enter its address and pairing code.",
            style = kitText(13.5f).copy(lineHeight = 1.4.em),
            color = Color.White.copy(alpha = .78f),
        )
        if (onT3Connect != null)
            ResinActionButton(
                "Sign in with T3 Connect",
                Icons.Outlined.Hub,
                onT3Connect,
                Modifier.fillMaxWidth(),
                height = 48.dp,
                iconSize = 19.dp,
                textSize = 15f,
                gap = 8.dp,
                enabled = !loading,
            )
    }
}

@Composable
private fun OrDivider() {
    val line = kitLine()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(line))
        Text(
            "or connect directly",
            style = kitText(12f, FontWeight.Medium),
            color = MaterialTheme.colorScheme.outline,
        )
        Box(Modifier.weight(1f).height(1.dp).background(line))
    }
}

/** A field with its label above and an optional hint below. */
@Composable
private fun PairField(label: String, hint: String? = null, field: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = kitText(12.5f, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        field()
        if (hint != null)
            Text(hint, style = kitText(12f), color = MaterialTheme.colorScheme.outline)
    }
}

/**
 * The screen's one action. Until there is an address it rests as a raised dark pill with muted
 * words, as the design draws it, rather than fading out; once it can connect it turns light.
 */
@Composable
private fun ConnectButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(25.dp)
    val fill by animateColorAsState(
        if (enabled) colors.onSurface else colors.surfaceContainerHigh, tween(150), label = "connect-fill"
    )
    val ink by animateColorAsState(
        if (enabled) colors.surface else colors.onSurfaceVariant, tween(150), label = "connect-ink"
    )
    val line = kitLine()
    val edge by animateColorAsState(if (enabled) line.copy(alpha = 0f) else line, tween(150), label = "connect-edge")
    Box(
        Modifier.fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = kitText(15f, FontWeight.SemiBold), color = ink, maxLines = 1)
    }
}
