package com.example.teethree.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.teethree.data.*
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.Currency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

@Composable
fun RichUsageScreen(
    repository: T3Repository,
    onBack: () -> Unit,
    onManageAccounts: (() -> Unit)? = null,
    configs: Map<String, JsonObject> = emptyMap(),
    environmentLabel: String = "Current environment",
) {
    val state by repository.state.collectAsStateWithLifecycle()
    val connection = repository.connectionId
    val generation = repository.connectionGeneration
    val tools = remember(repository) { UsageTools(repository) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val connected = state.connectionStatus == ConnectionStatus.Connected
    val diagnostics = connected && "diagnostics:read" in state.scopes
    var view by rememberSaveable(connection) { mutableStateOf("limits") }
    var days by rememberSaveable(connection) { mutableIntStateOf(30) }
    var refresh by remember(connection) { mutableIntStateOf(0) }
    var busy by remember(connection) { mutableStateOf(false) }
    var error by remember(connection) { mutableStateOf<String?>(null) }
    var status by remember(connection) { mutableStateOf<String?>(null) }
    var page by remember(connection) { mutableStateOf<Pair<Int, NativeUsageReport>?>(null) }
    val report = page?.second
    var refreshedProviders by remember(connection) { mutableStateOf<JsonArray?>(null) }
    var resetAccount by remember(connection) { mutableStateOf<NativeLimitAccount?>(null) }
    var cursorConfirmation by remember(connection) { mutableStateOf(false) }
    var failedAttempt by remember(connection) { mutableStateOf<String?>(null) }
    val totals =
        remember(report) {
            mergeNativeUsage(
                report
                    ?.let {
                        listOf(EnvironmentUsageReport(connection.orEmpty(), environmentLabel, it))
                    }
                    .orEmpty()
            )
        }
    val limitConfigs =
        remember(configs, state.serverConfig, refreshedProviders, connection) {
            configs.toMutableMap().apply {
                if (connection != null && state.serverConfig != null)
                    put(connection, state.serverConfig!!)
                if (connection != null && refreshedProviders != null)
                    put(
                        connection,
                        JsonObject(
                            get(connection).orEmpty() + ("providers" to refreshedProviders!!)
                        ),
                    )
            }
        }
    val limits = remember(limitConfigs) { collectNativeUsageLimits(limitConfigs) }
    val pools = remember(limits.accounts) { nativeLimitPools(limits.accounts) }
    val canReset = connected && "providers:manage" in state.scopes
    val accountsHeading = remember { BringIntoViewRequester() }
    fun current() =
        repository.connectionId == connection && repository.connectionGeneration == generation
    fun action(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        status = null
        scope.launch {
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (current()) error = failure.message ?: "Usage could not be refreshed."
            } finally {
                busy = false
            }
        }
    }
    fun openUsageLink(url: String) {
        safeUsageLink(url)?.let { safe ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, safe.toUri())) }
                .onFailure { error = "No app could open this usage page." }
        }
    }
    LaunchedEffect(state.serverConfig) { refreshedProviders = null }
    LaunchedEffect(
        connection,
        generation,
        connected,
        diagnostics,
        days,
        refresh,
        view == "limits",
    ) {
        if (!connected || connection == null) return@LaunchedEffect
        val attempt = "$days:$refresh:${view == "limits"}"
        if (failedAttempt == attempt) return@LaunchedEffect
        busy = true
        error = null
        try {
            if (view == "limits") {
                if ("orchestration:read" in state.scopes)
                    refreshedProviders = tools.refreshLimits().array("providers")
            } else if (diagnostics) {
                val window = nativeUsageWindow(days)
                if (refresh > 0) {
                    try {
                        tools.refreshRates()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        if (current())
                            status =
                                "Pricing could not be refreshed; showing the environment's available rates."
                    }
                }
                var latest = tools.summary(window)
                if (!current()) return@LaunchedEffect
                page = days to latest
                if (latest.refreshing) {
                    latest = tools.summary(window, awaitRefresh = true)
                    if (current()) page = days to latest
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (current()) {
                failedAttempt = attempt
                error =
                    (failure.message ?: "This environment could not report usage.") +
                        " If this server predates Usage, update it to use this view."
            }
        } finally {
            busy = false
        }
    }
    val checked =
        remember(view, limits, report) {
            if (view == "limits")
                (limits.accounts.map { it.checkedAt } + limits.quotaSources.map { it.checkedAt })
                    .mapNotNull(::usageInstantOrNull)
                    .maxOrNull()
            else report?.readAt?.let(::usageInstantOrNull)
        }
    Scaffold(
        topBar = {
            KitTopBar(
                "Usage",
                subtitle =
                    usageSubtitle(
                        if (view == "limits" && limitConfigs.size > 1)
                            "Across ${limitConfigs.size} saved environments"
                        else environmentLabel,
                        checked,
                    ),
                onBack = onBack,
                actions = {
                    IconButton(enabled = connected && !busy, onClick = { refresh += 1 }) {
                        Icon(
                            Icons.Outlined.Refresh,
                            "Refresh usage",
                            Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
    ) { insets ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 1100.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = insets.calculateTopPadding() + 4.dp,
                        bottom = insets.calculateBottomPadding() + 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cost" to "Cost", "tokens" to "Tokens", "limits" to "Limits").forEach {
                            (value, label) ->
                            KitChip(
                                label,
                                selected = view == value,
                                onClick = { view = value },
                                modifier = Modifier.height(32.dp),
                                enabled = !busy,
                            )
                        }
                    }
                    if (view != "limits")
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(1 to "24h", 7 to "7d", 30 to "30d", 90 to "90d").forEach {
                                (value, label) ->
                                KitChip(
                                    label,
                                    selected = days == value,
                                    onClick = { days = value },
                                    enabled = !busy,
                                )
                            }
                        }
                }
                if (!connected)
                    Note(
                        "Connect to an environment to refresh usage. Saved subscription limits may be out of date."
                    )
                error?.let { Note(it, ink = dangerInk()) }
                status?.let { Note(it) }
                if (view == "limits") {
                    if (pools.isNotEmpty() || limits.quotaSources.isNotEmpty())
                        Section(
                            "Subscription remaining",
                            trailing =
                                if (limits.accounts.isNotEmpty()) {
                                    {
                                        KitLabelAction(accountCount(limits.accounts.size)) {
                                            scope.launch { accountsHeading.bringIntoView() }
                                        }
                                    }
                                } else null,
                        ) {
                            if (pools.isNotEmpty())
                                KitCard {
                                    Column(
                                        Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        pools.forEach { pool ->
                                            UsageMeterRow(
                                                "${usageDriverLabel(pool.driver)} · ${pool.label}",
                                                pool.remaining,
                                                usageMeterInk(pool.driver, pool.remaining),
                                                limitPoolCaption(pool),
                                            )
                                        }
                                    }
                                }
                            limits.quotaSources.forEach { source ->
                                key(source.key) { QuotaSourceCard(source) }
                            }
                        }
                    if (limits.accounts.isEmpty() && limits.quotaSources.isEmpty())
                        Note(
                            "No subscription limits reported. Connect a supported provider account and refresh."
                        )
                    limits.notices.forEach { Note(it) }
                    if (limits.accounts.isNotEmpty() || onManageAccounts != null)
                        Section(
                            "Connected accounts",
                            Modifier.bringIntoViewRequester(accountsHeading),
                            gap = 10.dp,
                        ) {
                            limits.accounts.forEach { account ->
                                key(account.key) {
                                    UsageAccountCard(
                                        account,
                                        redeemable =
                                            canReset && account.redeemEnvironmentId == connection,
                                        busy = busy,
                                        onReset = { resetAccount = account },
                                        onOpenUsage = ::openUsageLink,
                                    )
                                }
                            }
                            if (onManageAccounts != null)
                                KitButton(
                                    "Manage provider accounts",
                                    onManageAccounts,
                                    Modifier.fillMaxWidth(),
                                    height = 42.dp,
                                    textSize = 13.5f,
                                )
                        }
                } else {
                    if (!diagnostics)
                        Note(
                            "This connection needs diagnostics:read permission to read transcript usage."
                        )
                    totals.warnings.forEach { Note(it, ink = dangerInk()) }
                    if (totals.duplicateSources.isNotEmpty())
                        Note(
                            "Counted once across environments sharing a transcript directory: ${totals.duplicateSources.joinToString()}"
                        )
                    val shown = report
                    if (shown != null && shown.version in 4..NATIVE_USAGE_CONTRACT_VERSION) {
                        val tokens = view == "tokens"
                        KitCard {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    if (tokens) usageTokenText(totals.tokens.total)
                                    else if (totals.records > 0 && totals.unpricedRecords >= totals.records)
                                        "Cost unavailable"
                                    else usageMoney(totals.cost),
                                    style = kitText(30f, FontWeight.SemiBold, tracking = -.6f),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "${totals.records} records · ${totals.sessions} distinct sessions · ${if (page?.first == 1) "past 24h" else "${page?.first} calendar days"}",
                                    style = kitText(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (busy)
                                    BusyLine("Updating the selected window…", style = kitText(12.5f))
                                if (totals.unpricedRecords > 0)
                                    Text(
                                        "${totals.unpricedRecords} records lack model prices. Cost totals include only priced usage.",
                                        style = kitText(12.5f),
                                        color = attentionInk(),
                                    )
                                Text(
                                    "Pricing: ${shown.pricing.string("status", "unavailable")} · ${shown.pricing.long("knownModels")} known models",
                                    style = kitText(11.5f),
                                    color = MaterialTheme.colorScheme.outline,
                                )
                                if (shown.modelFilter != null)
                                    Text(
                                        "The environment's usage model filter is applied.",
                                        style = kitText(11.5f),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                            }
                        }
                        UsageHistoryChart(
                            if (page?.first == 1) totals.hourly else totals.daily,
                            tokens,
                            shown.timeZone,
                        )
                        if (totals.providers.isNotEmpty())
                            Section("Providers") {
                                KitCard {
                                    totals.providers.forEachIndexed { index, provider ->
                                        UsageBreakdownRow(
                                            usageDriverLabel(provider.key),
                                            provider,
                                            tokens,
                                            divider = index < totals.providers.lastIndex,
                                        )
                                    }
                                }
                            }
                        Section("Token mix") {
                            KitCard {
                                AmountRow("Uncached input", usageTokenText(totals.tokens.input))
                                AmountRow("Cache reads", usageTokenText(totals.tokens.cacheRead))
                                AmountRow("Cache writes", usageTokenText(totals.tokens.cacheWrite))
                                AmountRow(
                                    "Output",
                                    usageTokenText(totals.tokens.output),
                                    subtitle =
                                        "Reasoning ${usageTokenText(totals.tokens.reasoning)} is included in output.",
                                    divider = false,
                                )
                            }
                        }
                        if (view == "cost")
                            Section("Cost details") {
                                KitCard {
                                    val costs =
                                        totals.categoryCosts.toList() +
                                            ("Estimated cache savings" to totals.cacheSavings) +
                                            totals.speedCosts.filterValues { it != 0.0 }.toList()
                                    costs.forEachIndexed { index, (label, cost) ->
                                        AmountRow(
                                            label,
                                            usageMoney(cost),
                                            divider = totals.records > 0 || index < costs.lastIndex,
                                        )
                                    }
                                    if (totals.records > 0)
                                        Text(
                                            "${usagePercent(totals.reportedRecords, totals.records)} provider-reported · ${usagePercent((totals.records - totals.reportedRecords - totals.unpricedRecords).coerceAtLeast(0), totals.records)} model-priced · ${usagePercent(totals.unpricedRecords, totals.records)} unpriced",
                                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            style = kitText(11.5f),
                                            color = MaterialTheme.colorScheme.outline,
                                        )
                                }
                            }
                        if (totals.models.isNotEmpty())
                            Section("Models") {
                                KitCard {
                                    totals.models.forEachIndexed { index, model ->
                                        UsageBreakdownRow(
                                            model.key,
                                            model,
                                            tokens,
                                            divider = index < totals.models.lastIndex,
                                            provider = usageDriverLabel(model.provider),
                                        )
                                    }
                                }
                            }
                        if (totals.records == 0L && !busy) Note("No usage records in this window.")
                        if (
                            shown.sources.any { it.action == "enableCursorKeychain" } &&
                                state.serverConfig?.array("providers")?.any { raw ->
                                    val provider = raw as? JsonObject
                                    provider?.string("driver") == "cursor" &&
                                        provider.string("status") == "ready"
                                } == true
                        )
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Note(
                                    "Cursor account usage requires access to your Cursor login in the environment's macOS Keychain."
                                )
                                KitButton(
                                    "Enable Cursor account usage",
                                    { cursorConfirmation = true },
                                    Modifier.fillMaxWidth(),
                                    height = 42.dp,
                                    textSize = 13.5f,
                                    enabled = connected && !busy && "settings:write" in state.scopes,
                                )
                            }
                    }
                }
                if (limits.externalLinks.isNotEmpty())
                    KitCard {
                        val links = limits.externalLinks.toList()
                        links.forEachIndexed { index, (url, label) ->
                            KitRow(
                                label,
                                divider = index < links.lastIndex,
                                chevron = false,
                                onClick = { openUsageLink(url) },
                                trailing = {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )
                        }
                    }
            }
            // Over the content rather than in it, so the page doesn't jump each time a refresh
            // starts and ends.
            if (busy)
                AuroProgressLine(
                    Modifier.align(Alignment.TopCenter)
                        .padding(top = insets.calculateTopPadding())
                        .padding(horizontal = 20.dp)
                        .widthIn(max = 1060.dp)
                        .fillMaxWidth(),
                    height = 2.dp,
                )
        }
    }
    resetAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { if (!busy) resetAccount = null },
            title = { Text("Use a reset credit?") },
            text = {
                Text(
                    "This redeems one credit on your account and clears its current rate-limit windows. It cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && canReset && account.redeemEnvironmentId == connection,
                    onClick = {
                        action {
                            status = tools.consumeResetCredit(account)
                            resetAccount = null
                            refreshedProviders = tools.refreshLimits().array("providers")
                        }
                    },
                ) {
                    Text("Use credit")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { resetAccount = null }) { Text("Cancel") }
            },
        )
    }
    if (cursorConfirmation)
        AlertDialog(
            onDismissRequest = { cursorConfirmation = false },
            title = { Text("Enable Cursor usage?") },
            text = {
                Text(
                    "The environment will read your Cursor login from macOS Keychain to obtain account usage. macOS may ask you to allow access."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        action {
                            tools.enableCursorKeychain()
                            cursorConfirmation = false
                            refresh += 1
                        }
                    },
                ) {
                    Text("Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { cursorConfirmation = false }) { Text("Cancel") }
            },
        )
}

/** A section: its small label, then its cards. */
@Composable
private fun Section(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    gap: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        KitSectionLabel(title, trailing = trailing)
        content()
    }
}

/** A quiet card for a notice that sits between sections. */
@Composable
private fun Note(text: String, ink: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .53f))
            .border(1.dp, kitLine(), shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Info, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.outline)
        val style = kitText(12f)
        Text(text, style = style.copy(lineHeight = style.fontSize * 1.35f), color = ink)
    }
}

/** A row whose amount is the point: the title on the left, the amount in mono on the right. */
@Composable
private fun AmountRow(
    title: String,
    amount: String,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    KitRow(
        title,
        subtitle = subtitle,
        divider = divider,
        chevron = false,
        trailing = {
            Text(
                amount,
                style = kitText(13f, FontWeight.Medium, mono = true),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        },
    )
}

@Composable
private fun UsageBreakdownRow(
    label: String,
    value: UsageBreakdown,
    tokens: Boolean,
    divider: Boolean,
    provider: String? = null,
) {
    AmountRow(
        label,
        if (tokens) usageTokenText(value.tokens.total)
        else if (value.costUnknown) "Unpriced" else usageMoney(value.cost),
        subtitle =
            listOfNotNull(
                    provider,
                    "${value.records} records",
                    if (value.unpricedRecords > 0) "${value.unpricedRecords} unpriced" else null,
                )
                .joinToString(" · "),
        divider = divider,
    )
}

/** A user-hosted quota source: its accounts and their windows, as the source reports them. */
@Composable
private fun QuotaSourceCard(source: NativeQuotaSource) {
    KitCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    source.label,
                    style = kitText(15.5f, FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (source.checkedAt.isNotBlank())
                    Text(
                        "Checked ${usageDate(source.checkedAt)}",
                        style = kitText(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
            source.accounts.forEach { account ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        account.label,
                        style = kitText(13.5f, FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (account.windows.isEmpty())
                        Text(
                            "No limits reported.",
                            style = kitText(11.5f),
                            color = MaterialTheme.colorScheme.outline,
                        )
                    account.windows.forEach { window ->
                        UsageMeterRow(
                            window.label,
                            window.remaining,
                            usageMeterInk("", window.remaining),
                            window.resetsAt?.let { "Resets ${usageDate(it)}" },
                        )
                    }
                }
            }
        }
    }
}

/**
 * An account and what it can do. With nothing to reveal, redeem or open, it is a single line that
 * opens onto its limits; otherwise a card with its credits and actions under the name.
 */
@Composable
private fun UsageAccountCard(
    account: NativeLimitAccount,
    redeemable: Boolean,
    busy: Boolean,
    onReset: () -> Unit,
    onOpenUsage: (String) -> Unit,
) {
    var expanded by rememberSaveable(account.key) { mutableStateOf(false) }
    var revealed by rememberSaveable(account.key) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val driver = usageDriverLabel(account.driver)
    val title = account.name.takeIf { it != account.driver } ?: driver
    val details = listOfNotNull(driver.takeIf { it != title }, account.plan, account.sourceLabel)
    val windows = effectiveNativeLimitWindows(account)
    val credit = account.credits
    val compact = account.email == null && credit == null && account.externalUrl == null
    val toggleLabel = if (expanded) "Hide account limits" else "Show account limits"
    KitCard {
        if (compact) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(onClickLabel = toggleLabel) { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KitIconBadge(usageProviderIcon(account.driver), usageProviderInk(account.driver), size = 32.dp, iconSize = 16.dp)
                AccountTitles(
                    title,
                    (details + windows.map { "${it.label} ${it.remaining}%" })
                        .joinToString(" · ")
                        .ifEmpty { null },
                    Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowDown
                    else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    Modifier.size(18.dp),
                    tint = colors.outline,
                )
            }
            if (expanded)
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AccountLimits(account, windows)
                }
        } else {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    KitIconBadge(usageProviderIcon(account.driver), usageProviderInk(account.driver), size = 32.dp, iconSize = 15.dp)
                    AccountTitles(title, details.joinToString(" · ").ifEmpty { null }, Modifier.weight(1f))
                    if (account.email != null)
                        SmallPill(if (revealed) "Hide email" else "Reveal email") { revealed = !revealed }
                }
                if (revealed)
                    account.email?.let {
                        Text(it, style = kitText(11.5f, mono = true), color = colors.onSurfaceVariant)
                    }
                credit?.let { CreditsBox(it, redeemable) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(toggleLabel, style = kitText(13f, FontWeight.Medium), color = accentInk())
                            Icon(
                                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                null,
                                Modifier.size(16.dp),
                                tint = accentInk(),
                            )
                        }
                    }
                    if (credit != null && credit.available > 0 && account.redeemInput != null)
                        KitButton(
                            "Use reset credit",
                            onReset,
                            height = 28.dp,
                            textSize = 12f,
                            enabled = redeemable && !busy,
                        )
                }
                if (expanded) AccountLimits(account, windows)
                account.externalUrl?.let { url ->
                    KitButton(
                        "Manage account usage",
                        { onOpenUsage(url) },
                        Modifier.fillMaxWidth(),
                        height = 36.dp,
                        trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountTitles(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(title, style = kitText(15.5f, FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
        if (subtitle != null)
            Text(subtitle, style = kitText(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountLimits(account: NativeLimitAccount, windows: List<NativeLimitWindow>) {
    windows.forEach { window ->
        UsageMeterRow(
            window.label,
            window.remaining,
            usageMeterInk(account.driver, window.remaining),
            listOfNotNull(window.resetsAt?.let { "Resets ${usageDate(it)}" }, nativeLimitPace(window))
                .joinToString(" · ")
                .ifEmpty { null },
        )
    }
    Text(
        "Checked ${usageDate(account.checkedAt)}",
        style = kitText(11.5f),
        color = MaterialTheme.colorScheme.outline,
    )
}

/** The account's banked reset credits, set into the card like a receipt. */
@Composable
private fun CreditsBox(credit: NativeResetCredits, redeemable: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surface.copy(alpha = .56f))
            .border(1.dp, kitLine(), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                resetCreditsText(credit.available),
                Modifier.weight(1f),
                style = kitText(13f, FontWeight.Medium),
                color = colors.onSurface,
            )
            credit.nextExpiresAt?.let {
                Text("Exp ${usageDay(it)}", style = kitText(11.5f, mono = true), color = colors.onSurfaceVariant)
            }
        }
        if (credit.available > 0 && !redeemable)
            Text(
                "This connection cannot redeem this account’s reset credits.",
                style = kitText(11.5f),
                color = colors.outline,
            )
    }
}

/** A small quiet pill for a secondary action inside a card header, such as revealing an email. */
@Composable
private fun SmallPill(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = kitText(11.5f, FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
private fun UsageHistoryChart(periods: List<UsagePeriod>, tokens: Boolean, zone: String) {
    var selected by remember(periods) { mutableIntStateOf(periods.lastIndex.coerceAtLeast(0)) }
    val colors = MaterialTheme.colorScheme
    val bar = colors.onSurfaceVariant.copy(alpha = .35f)
    val chosen = accentInk()
    val values = periods.map { if (tokens) it.tokens.toDouble() else it.cost }
    val max = values.maxOrNull()?.coerceAtLeast(0.0) ?: 0.0
    fun amount(period: UsagePeriod) =
        if (tokens) usageTokenText(period.tokens) else usageMoney(period.cost)
    Section(
        if (periods.firstOrNull()?.key?.contains('T') == true) "Hourly usage" else "Daily usage"
    ) {
        KitCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                periods.getOrNull(selected)?.let { period ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            usagePeriodLabel(period.key, zone),
                            Modifier.weight(1f),
                            style = kitText(12.5f),
                            color = colors.onSurfaceVariant,
                        )
                        Text(amount(period), style = kitText(13f, FontWeight.Medium, mono = true), color = colors.onSurface)
                    }
                }
                Canvas(
                    Modifier.fillMaxWidth()
                        .height(160.dp)
                        .semantics {
                            contentDescription =
                                "Usage history. ${periods.size} periods. Exact values are available below."
                        }
                        .pointerInput(periods) {
                            detectTapGestures { point ->
                                if (periods.isNotEmpty())
                                    selected =
                                        ((point.x / size.width) * periods.size)
                                            .toInt()
                                            .coerceIn(periods.indices)
                            }
                        }
                ) {
                    if (max > 0 && periods.isNotEmpty()) {
                        val width = size.width / periods.size
                        val gap = (width * .18f).coerceIn(1f, 3.dp.toPx())
                        val radius = ((width - gap) / 2).coerceAtMost(3.dp.toPx())
                        values.forEachIndexed { index, value ->
                            val height = (value.coerceAtLeast(0.0) / max * size.height).toFloat()
                            if (height > 0f)
                                drawRoundRect(
                                    if (index == selected) chosen else bar,
                                    Offset(index * width + gap / 2, size.height - height),
                                    Size((width - gap).coerceAtLeast(1f), height),
                                    CornerRadius(radius),
                                )
                        }
                    }
                }
                var table by rememberSaveable { mutableStateOf(false) }
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { table = !table }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (table) "Hide history table" else "Show history table",
                        style = kitText(13f, FontWeight.Medium),
                        color = accentInk(),
                    )
                    Icon(
                        if (table) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        null,
                        Modifier.size(16.dp),
                        tint = accentInk(),
                    )
                }
                if (table)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        periods.forEach { period ->
                            Row {
                                Text(
                                    usagePeriodLabel(period.key, zone),
                                    Modifier.weight(1f),
                                    style = kitText(12f),
                                    color = colors.onSurfaceVariant,
                                )
                                Text(amount(period), style = kitText(12f, mono = true), color = colors.onSurface)
                            }
                        }
                    }
            }
        }
    }
}

/**
 * A provider's colour on meters and badges: violet for Codex, cyan for Claude, blue for
 * Antigravity. Any other provider keeps one of three more hues, the same one every time.
 */
@Composable
internal fun usageProviderInk(driver: String): Color {
    val dark = darkFramework()
    val blue = if (dark) Color(0xFF8AB4F8) else Color(0xFF1F5FBF)
    val peach = if (dark) Color(0xFFF4B183) else Color(0xFFA8521C)
    val lilac = if (dark) Color(0xFFE2A8F5) else Color(0xFF8A3BA3)
    return when (driver) {
        "" -> MaterialTheme.colorScheme.onSurfaceVariant
        "codex" -> runningInk()
        "claude",
        "claudeAgent" -> accentInk()
        "antigravity" -> blue
        "opencode" -> peach
        "cursor" -> lilac
        else -> listOf(blue, peach, lilac)[Math.floorMod(driver.hashCode(), 3)]
    }
}

/** A meter's fill: green while untouched, rose once nearly used up, the provider's colour between. */
@Composable
internal fun usageMeterInk(driver: String, remaining: Int): Color =
    when {
        remaining <= 10 -> dangerInk()
        remaining >= 100 -> T3Colors.success
        else -> usageProviderInk(driver)
    }

internal fun usageProviderIcon(driver: String): ImageVector =
    when (driver) {
        "" -> Icons.Outlined.AccountCircle
        "codex" -> Icons.Outlined.AutoAwesome
        "claude",
        "claudeAgent" -> Icons.Outlined.Bolt
        "antigravity" -> Icons.Outlined.RocketLaunch
        "opencode" -> Icons.Outlined.Code
        else -> Icons.Outlined.SmartToy
    }

/** A limit: what it is and how much is left, its meter, and a quiet line under it. */
@Composable
internal fun UsageMeterRow(
    title: String,
    remaining: Int,
    ink: Color,
    meta: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                Modifier.weight(1f),
                style = kitText(14f, FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "$remaining% left",
                style = kitText(12.5f, FontWeight.Medium, mono = true),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        AuroProgressLine(
            Modifier.fillMaxWidth(),
            progress = { remaining / 100f },
            height = 6.dp,
            colors = listOf(ink, ink),
        )
        if (meta != null)
            Text(meta, style = kitText(11.5f), color = MaterialTheme.colorScheme.outline)
    }
}

internal fun accountCount(count: Int) = if (count == 1) "1 account" else "$count accounts"

/** "1 account · resets Mon", "2 accounts · pooled average · resets 18:00", "1 account · full quota". */
internal fun limitPoolCaption(
    pool: NativeLimitPool,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val accounts =
        if (pool.accountCount > 1) "${pool.accountCount} accounts · pooled average" else "1 account"
    val reset = pool.resetsAt?.let { runCatching { Instant.parse(it) }.getOrNull() }?.takeIf { it.isAfter(now) }
    val tail =
        when {
            reset != null -> {
                val day = reset.atZone(zone).toLocalDate()
                val today = now.atZone(zone).toLocalDate()
                "resets " +
                    when {
                        day == today -> DateTimeFormatter.ofPattern("HH:mm").format(reset.atZone(zone))
                        day.isBefore(today.plusDays(7)) ->
                            day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        else -> DateTimeFormatter.ofPattern("MMM d").format(day)
                    }
            }
            pool.remaining >= 100 -> "full quota"
            else -> null
        }
    return listOfNotNull(accounts, tail).joinToString(" · ")
}

internal fun resetCreditsText(available: Long) =
    if (available == 1L) "1 reset credit banked" else "$available reset credits banked"

/** "checked 15:32" for today, with the date in front for an older check. */
internal fun checkedPhrase(at: Instant, now: Instant, zone: ZoneId): String {
    val time = at.atZone(zone)
    val pattern = if (time.toLocalDate() == now.atZone(zone).toLocalDate()) "HH:mm" else "MMM d, HH:mm"
    return "checked " + DateTimeFormatter.ofPattern(pattern).format(time)
}

internal fun usageSubtitle(
    scope: String,
    checked: Instant?,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String = if (checked == null) scope else "$scope · ${checkedPhrase(checked, now, zone)}"

private fun usageInstantOrNull(value: String): Instant? =
    runCatching { Instant.parse(value) }.getOrNull()?.takeUnless { it == Instant.EPOCH }

private fun usageMoney(value: Double) =
    NumberFormat.getCurrencyInstance()
        .apply { currency = Currency.getInstance("USD") }
        .format(value)

private fun usageTokenText(value: Long): String =
    when {
        value >= 1_000_000_000 -> "%.2fB tokens".format(value / 1_000_000_000.0)
        value >= 1_000_000 -> "%.2fM tokens".format(value / 1_000_000.0)
        value >= 1_000 -> "%.1fK tokens".format(value / 1_000.0)
        else -> "${NumberFormat.getIntegerInstance().format(value)} tokens"
    }

private fun usagePercent(count: Long, total: Long) =
    "%.1f%%".format(if (total > 0) count * 100.0 / total else 0.0)

private fun usageDriverLabel(value: String) = providerDriverLabel(value)

private fun usageDate(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("MMM d, HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(value))
}
    .getOrDefault(value)

private fun usageDay(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("MMM d").withZone(ZoneId.systemDefault()).format(Instant.parse(value))
}
    .getOrDefault(value)

private fun usagePeriodLabel(value: String, zone: String): String =
    if (value.contains('T'))
        runCatching {
                DateTimeFormatter.ofPattern("MMM d, HH:mm")
                    .withZone(ZoneId.of(zone))
                    .format(Instant.parse(value))
            }
            .getOrDefault(value)
    else value
