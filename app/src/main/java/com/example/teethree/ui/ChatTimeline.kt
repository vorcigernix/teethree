package com.example.teethree.ui

import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.teethree.data.ChatAttachment
import com.example.teethree.data.ThreadSearchJump
import com.example.teethree.data.TimelineItem
import com.example.teethree.data.composerEditableText
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun ChatTimeline(
    timeline: List<TimelineItem>,
    modifier: Modifier = Modifier,
    list: LazyListState = rememberLazyListState(),
    loading: Boolean = false,
    hasOlderMessages: Boolean = false,
    historyLoading: Boolean = false,
    historyRevision: Long = 0,
    historyFailed: Boolean = false,
    onLoadOlder: () -> Unit = {},
    onOpenAttachment: (ChatAttachment) -> Unit = {},
    onOpenMcpApp: ((TimelineItem) -> Unit)? = null,
    renderMcpApp: (@Composable (TimelineItem) -> Unit)? = null,
    searchJump: ThreadSearchJump? = null,
    onSearchJumpFinished: (String, String?) -> Unit = { _, _ -> },
    onLoadThrough: (String) -> Unit = { onLoadOlder() },
    speakingItemId: String? = null,
    onSkipSpeaking: () -> Unit = {},
    /** Whether the newest plan's current step is the agent working or the agent waiting on you. */
    planLive: PlanLive = PlanLive.None,
    /** Opens what a run's checkpoint saved. Offered on the cards whose checkpoint is in [reviewable]. */
    onReviewChanges: ((TurnChanges) -> Unit)? = null,
    /** The checkpoints the desktop can show the changes of. */
    reviewable: Set<String> = emptySet(),
    /** The checkpoint whose changes are being loaded right now. */
    reviewing: String? = null,
    /** The newest turn is still going, so what it changed is not final yet. */
    turnRunning: Boolean = false,
    bottomPadding: Dp = 12.dp,
    footer: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var following by rememberSaveable { mutableStateOf(true) }
    var savedAnchor by rememberSaveable { mutableStateOf<String?>(null) }
    var savedOffset by rememberSaveable { mutableStateOf(0) }
    var restoring by remember { mutableStateOf(!following && savedAnchor != null) }
    var attemptedRevision by remember { mutableStateOf<Long?>(null) }
    var restoredPages by remember { mutableStateOf(0) }
    var finishedJumpId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedEntry by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedQuery by rememberSaveable { mutableStateOf("") }
    var focusedOccurrence by rememberSaveable { mutableStateOf(0) }
    var jumpPlacement by remember(searchJump?.id) { mutableStateOf<Pair<String, Float?>?>(null) }
    var jumpHistoryRevision by remember(searchJump?.id) { mutableStateOf<Long?>(null) }
    var materializedJumpId by remember { mutableStateOf<String?>(null) }
    val pendingJump = searchJump?.takeIf { it.id != finishedJumpId }
    val latestPendingJump = rememberUpdatedState(pendingJump)
    val atBottom by remember {
        derivedStateOf {
            list.layoutInfo.visibleItemsInfo.lastOrNull()?.let {
                // The bottom padding sits under the floating dock, so it doesn't count as visible.
                it.key == "chat-tail" &&
                    it.offset + it.size <=
                        list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding
            } ?: true
        }
    }
    val newest = timeline.lastOrNull()
    val tailIndex =
        timeline.size + (if (hasOlderMessages) 1 else 0) + (if (footer != null) 1 else 0)
    val steps = remember(timeline) { activitySteps(timeline) }
    val summaries =
        remember(timeline, steps) {
            timeline.indices
                .groupBy { steps[it]?.segmentId }
                .filterKeys { it != null }
                .mapValues { (_, indices) -> activitySummary(indices.map(timeline::get)) }
        }
    val extras = remember(timeline, turnRunning) { turnExtras(timeline, turnRunning) }
    // The thread reads as outcomes: a run of steps is one summary line until you open it. What
    // the agent is doing this moment is in the dock, not here. The ones you opened stay open
    // through a rotation and a visit to a subagent.
    val openedSegments =
        rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
            mutableStateListOf<String>()
        }
    // A step on its own is already one line, so it just shows.
    val segmentCollapsed: (ActivityStep) -> Boolean = { it.count > 1 && it.segmentId !in openedSegments }

    DisposableEffect(list) {
        onDispose {
            if (!following && !restoring) {
                val first =
                    list.layoutInfo.visibleItemsInfo.firstOrNull {
                        it.index == list.firstVisibleItemIndex
                    }
                if (first != null && first.key != "load-older" && first.key != "chat-tail") {
                    savedAnchor = first.key as? String
                    savedOffset = list.firstVisibleItemScrollOffset
                }
            }
        }
    }

    // Only a scroll gesture changes follow mode; incoming items must not pull a reader to the
    // bottom.
    LaunchedEffect(list) {
        snapshotFlow {
            val layout = list.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()
            Triple(
                list.isScrollInProgress,
                last?.key == "chat-tail" &&
                    last.offset + last.size <= layout.viewportEndOffset - layout.afterContentPadding,
                layout.totalItemsCount,
            )
        }
            .collect { (moving, atEnd, total) ->
                if (latestPendingJump.value != null) return@collect
                if (moving) {
                    following = atEnd
                    restoring = false
                } else if (!following && !restoring) {
                    val first =
                        list.layoutInfo.visibleItemsInfo.firstOrNull {
                            it.index == list.firstVisibleItemIndex
                        }
                    if (first != null && first.key != "load-older" && first.key != "chat-tail") {
                        savedAnchor = first.key as? String
                        savedOffset = list.firstVisibleItemScrollOffset
                    }
                } else if (following && !atEnd && total > 0) list.requestScrollToItem(total - 1)
            }
    }
    LaunchedEffect(newest, tailIndex, pendingJump?.id) {
        if (pendingJump == null && following && !list.isScrollInProgress && timeline.isNotEmpty())
            list.requestScrollToItem(tailIndex)
    }
    LaunchedEffect(
        searchJump?.id,
        timeline,
        loading,
        historyLoading,
        hasOlderMessages,
        historyRevision,
        historyFailed,
        jumpPlacement,
    ) {
        val jump = searchJump?.takeIf { it.id != finishedJumpId } ?: return@LaunchedEffect
        following = false
        restoring = false
        focusedEntry = jump.entryId
        focusedQuery = jump.query
        focusedOccurrence = jump.occurrence
        if (loading) return@LaunchedEffect
        val index = timeline.indexOfFirst { it.searchEntryId == jump.entryId }
        if (index >= 0) {
            val row = timeline[index]
            val placement = jumpPlacement?.takeIf { it.first == row.id }
            if (placement != null) {
                val offset = placement.second?.roundToInt()?.coerceAtLeast(0) ?: 0
                list.scrollToItem(index + if (hasOlderMessages) 1 else 0, offset)
                savedAnchor = row.id
                savedOffset = offset
                finishedJumpId = jump.id
                onSearchJumpFinished(
                    jump.id,
                    if (placement.second == null)
                        "Opened the matching message. Its exact occurrence uses content this renderer cannot highlight."
                    else null,
                )
            } else if (materializedJumpId != jump.id) {
                materializedJumpId = jump.id
                list.requestScrollToItem(index + if (hasOlderMessages) 1 else 0)
            }
        } else if (!historyLoading && (historyFailed || !hasOlderMessages)) {
            finishedJumpId = jump.id
            focusedEntry = null
            onSearchJumpFinished(
                jump.id,
                "The matching message is no longer available in this chat. Search again to refresh the results.",
            )
        } else if (!historyLoading && jumpHistoryRevision != historyRevision) {
            jumpHistoryRevision = historyRevision
            onLoadThrough(jump.entryId)
        }
    }
    LaunchedEffect(
        timeline,
        loading,
        hasOlderMessages,
        historyLoading,
        historyRevision,
        historyFailed,
        pendingJump?.id,
    ) {
        if (!restoring || loading || pendingJump != null) return@LaunchedEffect
        if (savedAnchor == "chat-footer") {
            list.requestScrollToItem(
                timeline.size + if (hasOlderMessages) 1 else 0,
                if (footer != null) savedOffset else 0,
            )
            restoring = false
            return@LaunchedEffect
        }
        val index = timeline.indexOfFirst { it.id == savedAnchor }
        if (index >= 0) {
            list.requestScrollToItem(index + if (hasOlderMessages) 1 else 0, savedOffset)
            restoring = false
        } else if (!historyLoading && hasOlderMessages && attemptedRevision != historyRevision) {
            if (restoredPages < 20) {
                attemptedRevision = historyRevision
                restoredPages += 1
                onLoadOlder()
            } else {
                restoring = false
            }
        } else if (!historyLoading && (!hasOlderMessages || historyFailed)) {
            restoring = false
        }
    }
    Box(modifier) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag("chat-history"),
            contentPadding =
                PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding),
            // Spacing is applied per row so consecutive activity steps share one unbroken rail.
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (hasOlderMessages)
                item(key = "load-older", contentType = "history-control") {
                    TextButton(
                        onClick = onLoadOlder,
                        enabled = !historyLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (historyLoading)
                            BusyLine("Loading earlier messages…", style = MaterialTheme.typography.labelLarge)
                        else Text("Load earlier messages")
                    }
                }
            itemsIndexed(timeline, key = { _, it -> it.id }, contentType = { _, it -> it.type }) {
                index,
                item ->
                val find =
                    if (focusedEntry != null && item.searchEntryId == focusedEntry)
                        MarkdownFind(focusedQuery, focusedOccurrence)
                    else null
                val step = steps[index]
                // A to-do list is drawn as the turn's plan card, under the message that opened
                // the turn, and a checkpoint as the files-changed card under its reply; in place
                // they take no room.
                if (item.isDrawnElsewhere(extras)) {
                    // A search hit in one of them has no row to scroll to: settle on the item.
                    if (find != null) LaunchedEffect(item.id) { jumpPlacement = item.id to null }
                    return@itemsIndexed
                }
                val topGap =
                    when {
                        index == 0 && !hasOlderMessages -> 0.dp
                        step != null && !step.first -> 0.dp
                        else -> TimelineBlockGap
                    }
                TimelineRow(
                    item,
                    onOpenAttachment,
                    onOpenMcpApp,
                    renderMcpApp,
                    find,
                    step = step,
                    segmentCollapsed = step != null && segmentCollapsed(step),
                    onToggleSegment = {
                        step?.let { if (!openedSegments.remove(it.segmentId)) openedSegments.add(it.segmentId) }
                    },
                    segmentSummary = step?.let { summaries[it.segmentId] }.orEmpty(),
                    topGap = topGap,
                    readingAloud = item.id == speakingItemId,
                    onSkipReading = onSkipSpeaking,
                    plan = extras.plans[item.id],
                    planLive = if (item.id == extras.lastPlanAnchor) planLive else PlanLive.None,
                    changes = extras.changes[item.id],
                    onReviewChanges =
                        extras.changes[item.id]?.let { changes ->
                            // Without a checkpoint the desktop can show, there is no diff that
                            // is this card's: not a stopped run's, not one outside a repository.
                            onReviewChanges?.takeIf { changes.checkpointId in reviewable }?.let { { it(changes) } }
                        },
                    reviewing = reviewing != null && extras.changes[item.id]?.checkpointId == reviewing,
                    replyActions = item.id in extras.replies,
                ) { top ->
                    jumpPlacement = item.id to top
                }
            }
            if (footer != null) item(key = "chat-footer", contentType = "footer") { footer() }
            item(key = "chat-tail", contentType = "history-anchor") {
                Spacer(Modifier.height(1.dp))
            }
        }
        if (timeline.isEmpty() && footer == null) {
            // With the link down nothing is loading yet, so the words stand without the ring.
            if (loading && LocalLink.current?.phase?.offline != true)
                BusyLine("Loading messages…", Modifier.align(Alignment.Center))
            else
                Text(
                    if (loading) "Loading messages…" else "Messages will appear here.",
                    Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
        if (restoring)
            Surface(
                modifier = Modifier.align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
            ) {
                BusyLine(
                    "Restoring reading position…",
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        if (pendingJump != null)
            Surface(
                Modifier.align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BusyLine(
                        "Opening search result…",
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = {
                            finishedJumpId = pendingJump.id
                            focusedEntry = null
                            onSearchJumpFinished(pendingJump.id, null)
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            }
        if (!atBottom && timeline.isNotEmpty()) {
            // A small round ↓ just above the dock: with the chat showing through the glass, it
            // says there's more below.
            Surface(
                onClick = {
                    pendingJump?.let {
                        finishedJumpId = it.id
                        onSearchJumpFinished(it.id, null)
                    }
                    focusedEntry = null
                    scope.launch {
                        list.scrollToItem(tailIndex)
                        following = true
                        savedAnchor = null
                        restoring = false
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = bottomPadding)
                        .dropShadow(
                            CircleShape,
                            androidx.compose.ui.graphics.shadow.Shadow(
                                radius = 8.dp,
                                color = Color(0xFF191C20).copy(alpha = 0.12f),
                                offset = androidx.compose.ui.unit.DpOffset(0.dp, 2.dp),
                            ),
                        )
                        .size(44.dp)
                        .testTag("jump-to-latest"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ArrowDownward, "Jump to latest message", Modifier.size(20.dp))
                }
            }
        }
    }
}

private class TimelineFindPosition(private val onPosition: (Float?) -> Unit) {
    var row: LayoutCoordinates? = null
    var content: LayoutCoordinates? = null
    var top: Float? = null
    var ready = false

    fun report() {
        if (!ready) return
        val outer = row ?: return
        val inner = content ?: return
        if (outer.isAttached && inner.isAttached)
            onPosition(top?.let { outer.localPositionOf(inner, Offset.Zero).y + it })
    }
}

@Composable
private fun TimelineRow(
    item: TimelineItem,
    onOpenAttachment: (ChatAttachment) -> Unit,
    onOpenMcpApp: ((TimelineItem) -> Unit)?,
    renderMcpApp: (@Composable (TimelineItem) -> Unit)?,
    find: MarkdownFind? = null,
    step: ActivityStep? = null,
    segmentCollapsed: Boolean = false,
    onToggleSegment: () -> Unit = {},
    topGap: Dp = 0.dp,
    readingAloud: Boolean = false,
    onSkipReading: () -> Unit = {},
    segmentSummary: List<String> = emptyList(),
    plan: TimelineItem? = null,
    planLive: PlanLive = PlanLive.None,
    changes: TurnChanges? = null,
    onReviewChanges: (() -> Unit)? = null,
    reviewing: Boolean = false,
    replyActions: Boolean = false,
    onFindPosition: (Float?) -> Unit = {},
) {
    val user = item.type == "user"
    val message = user || item.type == "assistant"
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val latestPosition = rememberUpdatedState(onFindPosition)
    val position = remember(item.id, find) { TimelineFindPosition { latestPosition.value(it) } }
    LaunchedEffect(item.id, item.text, find) {
        if (find != null && (item.text.isEmpty() || (!message && item.type != "plan")))
            latestPosition.value(null)
    }
    val findModifier =
        if (find == null) Modifier
        else
            Modifier.onGloballyPositioned {
                position.content = it
                position.report()
            }
    val reportPosition: (Float?) -> Unit = {
        position.top = it
        position.ready = true
        position.report()
    }
    Column(
        Modifier.fillMaxWidth()
            .testTag("message:${item.id}")
            .then(
                if (find == null) Modifier
                else
                    Modifier.onGloballyPositioned {
                        position.row = it
                        position.report()
                    }
            )
            .padding(top = topGap),
        horizontalAlignment = if (user) Alignment.End else Alignment.Start,
    ) {
        if (message) {
            if (readingAloud) ReadingAloudRow(onSkipReading)
            else if (!user && item.streaming) AgentMark(22.dp, active = true)
            val spokenKey = remember(user, item.text) { if (user) SpokenMessages.key(item.text) else null }
            val spokenMs = spokenKey?.let(SpokenMessages::duration)
            Surface(
                color =
                    if (user) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                // Your messages hang from the right edge, the tail corner pointing at the dock.
                shape = if (user) RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp) else RectangleShape,
                modifier =
                    Modifier.padding(start = if (user) 32.dp else 0.dp).widthIn(max = 840.dp),
            ) {
                Column {
                    if (spokenMs != null) SpokenMeta(spokenMs)
                    if (item.text.isNotEmpty() || item.streaming)
                        MarkdownMessage(
                            (if (user && item.context != null)
                                    composerEditableText(item.text, item.context)
                                else item.text)
                                .ifEmpty { if (item.streaming) "Working…" else "" },
                            Modifier.padding(
                                    start = if (user) 16.dp else 0.dp,
                                    end = if (user) 16.dp else 0.dp,
                                    top = if (spokenMs != null) 4.dp else if (user) 12.dp else 0.dp,
                                    bottom = if (user) 12.dp else 0.dp,
                                )
                                .then(findModifier),
                            find = find,
                            onFindPosition = reportPosition,
                        )
                }
            }
            ComposerContextStrip(item.context, enabled = false, onRemove = null)
            if (item.attachments.isNotEmpty()) {
                val pictures = LocalMessageImages.current
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(item.attachments, key = { it.id }) { attachment ->
                        if (pictures != null && attachment.isPicture())
                            AttachmentThumbnail(attachment, pictures) { onOpenAttachment(attachment) }
                        else
                            AssistChip(
                                onClick = { onOpenAttachment(attachment) },
                                label = { Text(attachment.name) },
                            )
                    }
                }
            }
            // What the turn set out to do sits under the request; what it changed, under the reply.
            if (user && plan != null)
                PlanCard(planSteps(plan), planLive, Modifier.padding(top = TimelineBlockGap))
            val actions = !user && replyActions && !item.streaming && item.text.isNotBlank()
            if (actions) ReplyActions(item.text)
            if (!user && changes != null && !item.streaming)
                ChangesCard(
                    changes,
                    onReviewChanges,
                    Modifier.padding(top = if (actions) 4.dp else TimelineBlockGap),
                    opening = reviewing,
                )
        } else if (item.type == "todo_list") {
            // The turn's opening message is not loaded, so the plan stands where the list was.
            if (plan != null) PlanCard(planSteps(plan), planLive)
        } else if (item.type == "checkpoint") {
            // The run ended without a reply, so its changes stand where it was saved.
            if (changes != null) ChangesCard(changes, onReviewChanges, opening = reviewing)
        } else {
            val segment = step ?: ActivityStep(item.id, first = true, count = 1, working = 0, failed = 0)
            if (segment.first && segment.count > 1)
                ActivitySegmentHeader(
                    segment,
                    segmentSummary,
                    collapsed = segmentCollapsed,
                    onToggle = onToggleSegment,
                )
            // A search hit inside a collapsed segment still reveals its own row.
            if (!segmentCollapsed || find != null)
                ActivityStepRow(
                    item,
                    expanded = expanded,
                    onToggleDetails = { expanded = !expanded },
                    find = find,
                    modifier = findModifier,
                    reportPosition = reportPosition,
                )
            // A run that failed before it replied or was saved: its changes stand under its
            // last step, whether or not the steps are folded away.
            if (changes != null)
                ChangesCard(changes, onReviewChanges, Modifier.padding(top = TimelineBlockGap), opening = reviewing)
        }
        if (item.mcpApp != null) {
            if (renderMcpApp != null) renderMcpApp(item)
            else if (onOpenMcpApp != null)
                TextButton(onClick = { onOpenMcpApp(item) }) {
                    Text("Open ${item.mcpApp.tool} app")
                }
        }
    }
}

/** Space between conversation blocks; steps inside one activity segment sit flush. */
internal val TimelineBlockGap = 20.dp

/** Where a non-message timeline item sits inside its run of consecutive activity steps. */
@Immutable
internal data class ActivityStep(
    val segmentId: String,
    val first: Boolean,
    val count: Int,
    val working: Int,
    val failed: Int,
)

internal fun activitySteps(timeline: List<TimelineItem>): List<ActivityStep?> {
    val result = arrayOfNulls<ActivityStep>(timeline.size)
    var start = 0
    while (start < timeline.size) {
        if (timeline[start].endsRun()) {
            start++
            continue
        }
        var end = start
        while (end < timeline.size && !timeline[end].endsRun()) end++
        // A to-do list is the turn's plan and a checkpoint its changes: both are drawn as cards
        // and count for nothing here.
        val run = (start until end).filter { timeline[it].type !in CardTypes }
        val working = run.count { timeline[it].stepState() == StepState.Working }
        val failed = run.count { timeline[it].stepState() == StepState.Failed }
        run.forEach { index ->
            result[index] =
                ActivityStep(timeline[run.first()].id, index == run.first(), run.size, working, failed)
        }
        start = end
    }
    return result.asList()
}

// A proposed plan is something you are asked to read, so like a message it never folds into a
// run of steps.
private fun TimelineItem.endsRun() = type == "user" || type == "assistant" || type == "plan"

private val CardTypes = setOf("todo_list", "checkpoint")

private fun TimelineItem.isDrawnElsewhere(extras: TurnExtras) =
    (type == "checkpoint" && extras.changes[id] == null) || (type == "todo_list" && extras.plans[id] == null)

internal enum class StepState {
    Working,
    Succeeded,
    Failed,
    Other,
}

internal fun TimelineItem.stepState(): StepState =
    when (status.lowercase()) {
        "completed",
        "success",
        "succeeded",
        "done" -> StepState.Succeeded
        "failed",
        "error" -> StepState.Failed
        "running",
        "in_progress",
        "inprogress",
        "started" -> StepState.Working
        else -> if (streaming) StepState.Working else StepState.Other
    }

private val StepVerbs =
    setOf(
        "Read",
        "Edit",
        "Create",
        "Write",
        "Delete",
        "Remove",
        "Run",
        "Search",
        "Grep",
        "Find",
        "Fetch",
        "List",
        "Open",
        "View",
        "Update",
        "Apply",
        "Patch",
        "Move",
        "Rename",
        "Browse",
        "Call",
    )

private val GenericCommandTitles = setOf("tool", "command", "terminal", "shell")

/** Splits a step into the bold verb and the monospaced target shown in the design. */
internal fun stepLabel(item: TimelineItem): Pair<String, String?> {
    val title = item.title?.lineSequence()?.firstOrNull()?.trim().orEmpty()
    val detail = item.text.lineSequence().firstOrNull()?.trim().orEmpty()
    val head = title.substringBefore(' ')
    if (head in StepVerbs && title.length > head.length)
        return head to title.substring(head.length).trim()
    fun String.orNull() = takeIf(String::isNotBlank)
    return when (item.type) {
        // Some providers title every command "Tool"; the command itself leads the details.
        "command_execution" ->
            "Run" to
                (title.takeUnless { it.lowercase() in GenericCommandTitles }?.orNull()
                    ?: detail.orNull())
        "file_change" -> "Edit" to (detail.orNull() ?: title.orNull())
        "file_search" -> "Search" to (detail.orNull() ?: title.orNull())
        "web_search" -> "Search web" to (detail.orNull() ?: title.orNull())
        else ->
            (title.orNull()
                ?: item.type.replace('_', ' ').replace('-', ' ').replaceFirstChar {
                    it.uppercase()
                }) to null
    }
}

private fun stepIcon(type: String, verb: String): ImageVector =
    when {
        type == "command_execution" || verb == "Run" -> Icons.Outlined.Terminal
        verb == "Create" -> Icons.AutoMirrored.Outlined.NoteAdd
        type == "file_change" ||
            verb in setOf("Edit", "Write", "Update", "Apply", "Patch", "Move", "Rename") ->
            Icons.Outlined.EditNote
        type == "web_search" || verb == "Browse" || verb == "Fetch" -> Icons.Outlined.TravelExplore
        type == "file_search" || verb in setOf("Search", "Grep", "Find") -> Icons.Outlined.Search
        verb in setOf("Read", "View", "Open", "List") -> Icons.Outlined.Description
        type == "todo_list" -> Icons.Outlined.Checklist
        type == "plan" -> Icons.Outlined.Map
        type == "approval_request" -> Icons.Outlined.PanTool
        type == "user_input_request" -> Icons.AutoMirrored.Outlined.HelpOutline
        type == "reasoning" -> Icons.Outlined.Lightbulb
        else -> Icons.Outlined.Build
    }

/**
 * What a run of steps did, in the order it first did each kind of thing: "Explored 3 files",
 * "Edited 2 files", "Ran 1 command".
 */
internal fun activitySummary(run: List<TimelineItem>): List<String> {
    val counts = linkedMapOf<String, Int>()
    run.forEach { item ->
        val verb = stepLabel(item).first
        val kind =
            when {
                item.type == "command_execution" || verb == "Run" -> "ran"
                verb == "Create" -> "created"
                item.type == "file_change" ||
                    verb in setOf("Edit", "Write", "Update", "Apply", "Patch", "Move", "Rename") ->
                    "edited"
                item.type == "web_search" || verb in setOf("Search web", "Browse", "Fetch") ->
                    "browsed"
                item.type == "file_search" || verb in setOf("Search", "Grep", "Find") -> "searched"
                verb in setOf("Read", "View", "Open", "List") -> "explored"
                else -> "other"
            }
        counts[kind] = (counts[kind] ?: 0) + 1
    }
    fun count(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"
    fun times(n: Int) = if (n == 1) "once" else "$n times"
    return counts.map { (kind, n) ->
        when (kind) {
            "explored" -> "Explored ${count(n, "file")}"
            "edited" -> "Edited ${count(n, "file")}"
            "created" -> "Created ${count(n, "file")}"
            "ran" -> "Ran ${count(n, "command")}"
            "searched" -> "Searched ${times(n)}"
            "browsed" -> "Searched the web ${times(n)}"
            else -> count(n, "other step").replaceFirstChar { it.uppercase() }
        }
    }
}

/** "Explored 3 files · edited 2 files": one line for a whole segment. */
internal fun summaryLine(summary: List<String>) =
    summary
        .mapIndexed { index, part ->
            if (index == 0) part else part.replaceFirstChar { it.lowercase() }
        }
        .joinToString(" · ")

@Composable
private fun ActivitySegmentHeader(
    segment: ActivityStep,
    summary: List<String>,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    val label =
        listOfNotNull(
                "Working".takeIf { segment.working > 0 },
                summaryLine(summary).ifEmpty {
                    if (segment.count == 1) "1 step" else "${segment.count} steps"
                },
                "${segment.failed} failed".takeIf { segment.failed > 0 },
            )
            .joinToString(" · ")
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(bottom = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (collapsed) "Show steps" else "Hide steps",
                onClick = onToggle,
            )
            .padding(top = 2.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // The mark says how the run went: still going, failed, something was run to the end, or
        // only looked at and edited.
        when {
            segment.working > 0 -> AuroSpinner(size = 14.dp, strokeWidth = 1.5.dp)
            segment.failed > 0 -> Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp), tint = colors.error)
            summary.any { it.startsWith("Ran") } ->
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp), tint = T3Colors.success)
            else -> Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
        Text(label, fontSize = 13.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        Icon(
            if (collapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
            null,
            Modifier.size(18.dp),
            tint = colors.outline,
        )
    }
}

@Composable
private fun ActivityStepRow(
    item: TimelineItem,
    expanded: Boolean,
    onToggleDetails: () -> Unit,
    find: MarkdownFind?,
    modifier: Modifier,
    reportPosition: (Float?) -> Unit,
) {
    val state = item.stepState()
    val (verb, target) = remember(item.type, item.title, item.text) { stepLabel(item) }
    // A running step is lit in the colour of work in progress; the light leaves when it settles.
    val working = workingInk()
    val accent by animateColorAsState(
        if (state == StepState.Working) working else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(450),
        label = "step-accent",
    )
    val verbInk by animateColorAsState(
        if (state == StepState.Working) working else MaterialTheme.colorScheme.onSurface,
        tween(450),
        label = "step-verb",
    )
    val rail = MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier.fillMaxWidth()
            .drawBehind { drawRect(rail, size = Size(2.dp.toPx(), size.height)) }
            .padding(start = 6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (item.text.isNotBlank())
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = if (expanded) "Hide details" else "Show details",
                            onClick = onToggleDetails,
                        )
                    else Modifier
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(stepIcon(item.type, verb), null, Modifier.size(18.dp), tint = accent)
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    verb,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = verbInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (target != null)
                    Text(
                        target,
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = T3MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
            }
            StepStatus(state, item.status)
        }
        if (find != null && item.type == "plan")
            MarkdownMessage(
                item.text,
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp).then(modifier),
                find,
                reportPosition,
            )
        else if (expanded)
            SelectionContainer {
                Text(
                    item.text,
                    Modifier.padding(start = 10.dp, top = 2.dp, bottom = 6.dp)
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = T3MonoFontFamily,
                )
            }
    }
}

@Composable
private fun StepStatus(state: StepState, status: String) {
    val label = status.replace('_', ' ')
    when (state) {
        StepState.Succeeded ->
            Icon(Icons.Default.Check, label, Modifier.size(16.dp), tint = T3Colors.success)
        StepState.Failed ->
            Icon(
                Icons.Outlined.ErrorOutline,
                label,
                Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        StepState.Working ->
            Box(
                Modifier.size(16.dp).semantics { contentDescription = label.ifBlank { "running" } },
                contentAlignment = Alignment.Center,
            ) {
                AuroSpinner(size = 13.dp, strokeWidth = 1.5.dp)
            }
        StepState.Other ->
            if (label.isNotBlank())
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
    }
}
