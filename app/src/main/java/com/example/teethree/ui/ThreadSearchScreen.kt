package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.T3Repository
import com.example.teethree.data.T3Thread
import com.example.teethree.data.ThreadFindGroup
import com.example.teethree.data.ThreadFindMatch
import com.example.teethree.data.ThreadFindProblem
import com.example.teethree.data.ThreadFindResult
import com.example.teethree.data.ThreadSearchJump
import com.example.teethree.data.ThreadSearchTools
import com.example.teethree.data.TimelineItem
import com.example.teethree.data.threadFindProblem
import com.example.teethree.data.threadSearchSnippet
import kotlinx.coroutines.CancellationException

private data class FindRequest(
    val query: String,
    val index: Int? = null,
    val start: ThreadFindMatch? = null,
    val offset: Int = 0,
    val revision: Int = 0,
)

/**
 * The line over a nearby message: its turn and who wrote it, as far as the loaded history tells.
 * A message from before the loaded page knows neither, so it keeps the place of its matches in
 * the count instead.
 */
internal fun findMatchHead(group: ThreadFindGroup, turn: Long?, type: String?): String {
    val author =
        when (type) {
            "user" -> "You"
            "assistant" -> "Agent"
            "plan" -> "Plan"
            "user_input_request" -> "Question"
            else -> null
        }
    val known = listOfNotNull(turn?.let { "Turn $it" }, author)
    return when {
        known.isEmpty() && group.count == 1 -> "Match ${group.startIndex + 1}"
        known.isEmpty() -> "Matches ${group.startIndex + 1}–${group.startIndex + group.count}"
        group.count == 1 -> known.joinToString(" · ")
        else -> (known + "${group.count} matches").joinToString(" · ")
    }
}

@Composable
fun ThreadSearchScreen(
    repository: T3Repository,
    thread: T3Thread,
    onBack: () -> Unit,
    onJump: (ThreadSearchJump) -> Unit,
) {
    val state by repository.state.collectAsState()
    val connectionId = repository.connectionId
    val keyboard = LocalSoftwareKeyboardController.current
    val tools = remember(repository) { ThreadSearchTools(repository) }
    var query by rememberSaveable(connectionId, thread.id) { mutableStateOf("") }
    var searchedQuery by rememberSaveable(connectionId, thread.id) { mutableStateOf("") }
    var request by
        remember(connectionId, thread.id) {
            mutableStateOf(
                searchedQuery
                    .takeIf { it.isNotBlank() && it == query.trim() }
                    ?.let { FindRequest(it) }
            )
        }
    var result by remember(connectionId, thread.id) { mutableStateOf<ThreadFindResult?>(null) }
    var pending by remember(connectionId, thread.id) { mutableStateOf(false) }
    var problem by remember(connectionId, thread.id) { mutableStateOf<ThreadFindProblem?>(null) }
    val connected =
        state.connectionStatus == ConnectionStatus.Connected && state.selectedThreadId == thread.id
    val canSearch = connected && query.isNotBlank()
    // A step to the previous or next match keeps the current one on screen until the step lands,
    // so the list and the bar under it don't blink away on every press.
    fun search(next: FindRequest = FindRequest(query.trim()), keepResult: Boolean = false) {
        keyboard?.hide()
        if (!keepResult) result = null
        problem = null
        searchedQuery = next.query
        request = next.copy(revision = (request?.revision ?: 0) + 1)
    }
    fun jump(entryId: String, occurrence: Int) {
        connectionId?.let {
            onJump(ThreadSearchJump(it, thread.id, entryId, occurrence, searchedQuery))
        }
    }
    LaunchedEffect(connectionId, thread.id, connected, request) {
        val current = request ?: return@LaunchedEffect
        if (!connected) {
            pending = false
            return@LaunchedEffect
        }
        pending = true
        problem = null
        try {
            tools
                .find(thread.id, current.query, current.index, current.start, current.offset)
                .collect { result = it }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            val canRead = "orchestration:read" in repository.state.value.scopes
            problem = threadFindProblem(failure, canRead)
        } finally {
            pending = false
        }
    }
    val found = result
    val match = found?.match
    val listState = rememberLazyListState()
    val selectedGroup = found?.navigation?.indexOfFirst { it.entryId == match?.entryId } ?: -1
    LaunchedEffect(found) {
        // A long chat sends the selected message in the middle of its neighbours; bring it up.
        if (selectedGroup < 0) return@LaunchedEffect
        if (listState.layoutInfo.totalItemsCount == 0) listState.scrollToItem(selectedGroup)
        else listState.animateScrollToItem(selectedGroup)
    }
    val entries =
        remember(state.timeline) {
            buildMap<String, TimelineItem> {
                for (item in state.timeline) item.searchEntryId?.let { putIfAbsent(it, item) }
            }
        }
    val turns =
        remember(state.history, thread.id) {
            state.history
                ?.takeIf { it.threadId == thread.id }
                ?.runs
                ?.associate { it.id to it.ordinal }
                .orEmpty()
        }
    fun turnOf(group: ThreadFindGroup): Long? =
        (group.runId ?: entries[group.entryId]?.runId)?.let { turns[it] }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            KitTopBar(
                "Find in chat",
                subtitle = thread.title,
                onBack = onBack,
                navigationDescription = "Back to chat",
            )
        },
        bottomBar = {
            if (found != null && match != null)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // The environment numbers matches only once it has counted them all.
                        val canStep = found.complete && !pending
                        fun step(offset: Int) =
                            search(
                                FindRequest(searchedQuery, start = match, offset = offset),
                                keepResult = true,
                            )
                        FindStepButton("Prev", Icons.Default.ArrowUpward, enabled = canStep) {
                            step(-1)
                        }
                        FindStepButton("Next", Icons.Default.ArrowDownward, enabled = canStep) {
                            step(1)
                        }
                        KitButton(
                            "Jump to message",
                            onClick = { jump(match.entryId, match.occurrence) },
                            modifier = Modifier.weight(1f),
                            style = KitButtonStyle.Primary,
                            height = 48.dp,
                            enabled = connectionId != null,
                        )
                    }
                }
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FindField(
                    query,
                    onValueChange = { value ->
                        if (value.length <= 200) {
                            query = value
                            request = null
                            result = null
                            problem = null
                            pending = false
                        }
                    },
                    onSearch = { if (canSearch) search() },
                    canSearch = canSearch,
                    counter =
                        found
                            ?.takeIf { it.complete && it.totalMatches > 0 }
                            ?.let { "${it.activeIndex + 1} / ${it.totalMatches}" },
                    counterDescription =
                        found
                            ?.takeIf { it.complete && it.totalMatches > 0 }
                            ?.let { "Match ${it.activeIndex + 1} of ${it.totalMatches}" },
                )
                Text(
                    "Searches full environment history, including earlier compacted turns.",
                    style = kitText(12f),
                    color = MaterialTheme.colorScheme.outline,
                )
                if (!connected)
                    Text(
                        "Connect to this environment to search its history.",
                        style = kitText(13f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                problem?.let {
                    FindProblemBanner(
                        it,
                        retryEnabled = connected && request != null,
                        onRetry = { request?.let { failed -> search(failed, keepResult = true) } },
                    )
                }
                if (pending && found == null)
                    BusyLine(
                        "Searching message history…",
                        Modifier.testTag("thread-search-loading"),
                        style = kitText(13f),
                    )
                if (found != null)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // The turns the nearby messages run across, top to bottom, when known.
                        val first = found.navigation.firstOrNull()?.let(::turnOf)
                        val last = found.navigation.lastOrNull()?.let(::turnOf)
                        FindCount(
                            found,
                            pending,
                            span =
                                if (first != null && last != null && first != last)
                                    "Turn $first → $last"
                                else null,
                        )
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            state = listState,
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(
                                found.navigation,
                                key = { _, group -> "${group.entryId}:${group.startIndex}" },
                            ) { index, group ->
                                val message = entries[group.entryId]
                                val selected = index == selectedGroup
                                val occurrence = if (selected) match?.occurrence ?: 0 else 0
                                FindMatchCard(
                                    head = findMatchHead(group, turnOf(group), message?.type),
                                    snippet =
                                        message?.text?.let {
                                            threadSearchSnippet(it, searchedQuery, occurrence)
                                        } ?: "Earlier message. Jump to it to load its context.",
                                    selected = selected,
                                    onClick = { jump(group.entryId, 0) },
                                )
                            }
                        }
                    }
                else if (!pending && problem == null)
                    Text(
                        "Enter a word or phrase to find its source in this chat.",
                        style = kitText(13f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
        }
    }
}

/** How far the search got: still counting, stopped short, nothing found, or how many matched. */
@Composable
private fun FindCount(found: ThreadFindResult, pending: Boolean, span: String?) {
    val tagged = Modifier.testTag("thread-search-count")
    when {
        !found.complete && pending ->
            BusyLine(
                "Found a match. Counting the rest of this chat…",
                tagged.padding(horizontal = 4.dp),
                style = kitText(12.5f),
            )
        // Counting stopped; the banner above says why, and the match found first still opens.
        !found.complete -> KitSectionLabel("Found a match", tagged)
        found.totalMatches == 0 ->
            Text(
                "No matches in this chat.",
                tagged.padding(horizontal = 4.dp),
                style = kitText(13.5f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        else ->
            KitSectionLabel(
                "Matches · ${found.totalMatches} found",
                tagged,
                trailing = {
                    if (span != null)
                        Text(
                            span,
                            style = kitText(12f, FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                },
            )
    }
}

@Composable
private fun darkFindScreen() = MaterialTheme.colorScheme.surface.luminance() < .5f

/**
 * The search capsule: the search mark, which also runs the search for keyboards without a search
 * key, the query, the place of the selected match among all of them, and a clear button.
 */
@Composable
private fun FindField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    canSearch: Boolean,
    counter: String?,
    counterDescription: String?,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(25.dp)
    val textStyle = kitText(15.5f, FontWeight.Medium).copy(color = colors.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            Modifier.fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .testTag("thread-search-query"),
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(accentInk()),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth()
                    .height(50.dp)
                    .clip(shape)
                    .background(colors.surfaceContainer)
                    .border(
                        1.dp,
                        if (focused || value.isNotEmpty()) accentInk().copy(alpha = .33f)
                        else kitLine(),
                        shape,
                    )
                    .padding(start = 6.dp, end = if (value.isEmpty()) 14.dp else 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 40 wide to sit where the design puts the mark; touch still reaches 48.
                IconButton(
                    onClick = onSearch,
                    enabled = canSearch,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Default.Search,
                        "Search chat history",
                        Modifier.size(20.dp),
                        tint = accentInk(),
                    )
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty())
                        Text(
                            "Search all message history",
                            style = textStyle,
                            color = colors.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    field()
                }
                if (counter != null)
                    Text(
                        counter,
                        Modifier.padding(start = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .semantics { counterDescription?.let { contentDescription = it } },
                        style = kitText(12f, mono = true),
                        color = colors.onSurfaceVariant,
                    )
                if (value.isNotEmpty())
                    IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Default.Close,
                            "Clear search",
                            Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
            }
        },
    )
}

/** Why the search stopped, in fixed words, with a way to run the same step again. */
@Composable
private fun FindProblemBanner(
    problem: ThreadFindProblem,
    retryEnabled: Boolean,
    onRetry: () -> Unit,
) {
    val dark = darkFindScreen()
    val rose = dangerInk()
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (dark) Color(0xFF28141E) else Color(0xFFFDECF2))
            .border(1.dp, if (dark) Color(0x38FF7BA8) else rose.copy(alpha = .22f), shape)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp), tint = rose)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                "This chat could not be searched",
                style = kitText(13f, FontWeight.Medium),
                color = if (dark) Color(0xFFFFDCE8) else Color(0xFF6E1236),
            )
            Text(problem.detail, style = kitText(11.5f), color = rose.copy(alpha = .69f))
        }
        Text(
            "Retry",
            Modifier.clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .094f))
                .clickable(enabled = retryEnabled, role = Role.Button, onClick = onRetry)
                .alpha(if (retryEnabled) 1f else DisabledAlpha)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            style = kitText(12.5f, FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A nearby matching message; the selected one is raised and edged in cyan. */
@Composable
private fun FindMatchCard(head: String, snippet: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.surfaceContainerHigh else colors.surfaceContainer)
            .border(1.dp, if (selected) accentInk().copy(alpha = .33f) else kitLine(), shape)
            .clickable(onClickLabel = "Jump to message", onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                head,
                Modifier.weight(1f),
                style = kitText(11.5f, mono = true),
                color = if (selected) accentInk() else colors.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Text("Selected", style = kitText(11.5f, FontWeight.Medium), color = accentInk())
            }
        }
        Text(
            snippet,
            style = kitText(13.5f).copy(lineHeight = 1.4.em),
            color = colors.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Prev and Next: quiet pills beside the bar's main action. */
@Composable
private fun FindStepButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.height(48.dp)
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = colors.onSurface)
        Text(label, style = kitText(14f, FontWeight.Medium), color = colors.onSurface, maxLines = 1)
    }
}
