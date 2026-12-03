package app.shopping.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shopping.data.Item
import app.shopping.data.ShopList
import app.shopping.ui.theme.LocalAppColors
import app.shopping.ui.theme.LocalMotionScale
import app.shopping.ui.theme.ms
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TopInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
private val BottomInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
private val SideInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

@Composable
fun StatusLine(offline: Boolean, message: String?, onClearMessage: () -> Unit) {
    val c = LocalAppColors.current
    if (offline) {
        Text("Offline · changes will sync when you're back online", style = MaterialTheme.typography.labelMedium,
            color = c.secondary, modifier = Modifier.padding(horizontal = 24.dp).testTag("offline"))
    }
    if (message != null) {
        LaunchedEffect(message) { delay(5_000); onClearMessage() }
        Text(message, style = MaterialTheme.typography.bodyMedium, color = c.text,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp).testTag("message"))
    }
}

// ---------------------------------------------------------------- picker

@Composable
fun PickerScreen(
    providerLabel: String,
    lists: List<ShopList>,
    loading: Boolean,
    offline: Boolean,
    message: String?,
    onClearMessage: () -> Unit,
    onPick: (ShopList) -> Unit,
    onCreate: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val c = LocalAppColors.current
    var newName by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(TopInsets).padding(start = 24.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Your lists", style = MaterialTheme.typography.headlineMedium, color = c.text)
                Text(providerLabel, style = MaterialTheme.typography.bodyMedium, color = c.secondary)
            }
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            IconAction(Icons.Filled.Settings, "Settings", {
                focus.clearFocus(force = true)
                keyboard?.hide()
                onSettings()
            })
        }
        StatusLine(offline, message, onClearMessage)
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().windowInsetsPadding(SideInsets)) {
            when {
                loading && lists.isEmpty() -> CircularProgressIndicator(
                    color = c.text, trackColor = c.divider, strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp).align(Alignment.Center),
                )
                lists.isEmpty() -> Text("No lists yet. Create one below.", style = MaterialTheme.typography.bodyLarge,
                    color = c.secondary, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                else -> LazyColumn(Modifier.fillMaxSize().testTag("lists"), contentPadding = PaddingValues(vertical = 12.dp)) {
                    items(lists, key = { it.id }) { l ->
                        val source = remember { MutableInteractionSource() }
                        Column(Modifier.animateItem()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp)
                                    .pressScale(source)
                                    .clickable(source, indication = null, role = Role.Button) { onPick(l) }
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(l.title.ifEmpty { "Untitled" }, style = MaterialTheme.typography.bodyLarge,
                                    color = c.text, modifier = Modifier.weight(1f))
                                if (l.shared) {
                                    Text("Shared", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                                }
                            }
                            HorizontalDivider(color = c.divider, modifier = Modifier.padding(horizontal = 24.dp))
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(BottomInsets).padding(start = 24.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LineField(newName, { newName = it }, "Create new list", Modifier.weight(1f),
                onSubmit = { if (newName.isNotBlank()) { onCreate(newName); newName = "" } }, testTag = "new_list")
            Spacer(Modifier.width(12.dp))
            PillButton("Create", { onCreate(newName); newName = "" }, enabled = newName.isNotBlank(),
                modifier = Modifier.testTag("create_list"))
        }
    }
}

// ---------------------------------------------------------------- main list

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShoppingScreen(
    title: String,
    items: List<Item>,
    loaded: Boolean,
    offline: Boolean,
    message: String?,
    knownKeys: MutableSet<String>,
    onClearMessage: () -> Unit,
    onLists: () -> Unit,
    onCompleted: () -> Unit,
    onSettings: () -> Unit,
    onAdd: (String) -> Unit,
    onComplete: (Item) -> Unit,
    onDelete: (Item) -> Unit,
) {
    val c = LocalAppColors.current
    val haptics = rememberHaptics()
    val compact = LocalConfiguration.current.screenHeightDp < 480
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    /** Leaving the list for an overlay or another screen: drop focus so Back isn't eaten by the IME. */
    fun leave(action: () -> Unit) = {
        focus.clearFocus(force = true)
        keyboard?.hide()
        action()
    }
    var text by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val firstLoad = remember { mutableStateOf(knownKeys.isEmpty()) }

    fun submit() {
        val t = text.trim()
        if (t.isEmpty()) return
        haptics.tick()
        onAdd(t)
        text = ""
        scope.launch {
            delay(50)
            if (items.isNotEmpty()) listState.animateScrollToItem(items.size)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(TopInsets).padding(start = 24.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                val titleStyle = if (compact) MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp, lineHeight = 28.sp)
                else MaterialTheme.typography.headlineMedium
                if (compact) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextAction("‹ Lists", leave(onLists), Modifier.testTag("lists_action"))
                        Spacer(Modifier.width(16.dp))
                        Text(title, style = titleStyle, color = c.text, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("list_title"))
                    }
                } else {
                    TextAction("‹ Lists", leave(onLists), Modifier.testTag("lists_action"))
                    Text(title, style = titleStyle, color = c.text, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("list_title"))
                }
            }
            IconAction(Icons.Filled.Check, "Completed items", leave(onCompleted), Modifier.testTag("open_completed"))
            IconAction(Icons.Filled.Settings, "Settings", leave(onSettings), Modifier.testTag("open_settings"))
        }
        StatusLine(offline, message, onClearMessage)

        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().windowInsetsPadding(SideInsets)) {
            if (loaded && items.isEmpty()) {
                Text("Nothing to buy. Add an item below.", style = MaterialTheme.typography.bodyLarge, color = c.secondary,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag("empty"))
            } else if (!loaded && items.isEmpty()) {
                CircularProgressIndicator(color = c.text, trackColor = c.divider, strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp).align(Alignment.Center))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("items"),
                verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically),
                contentPadding = PaddingValues(vertical = 16.dp),
            ) {
                items(items, key = { it.key }) { item ->
                    val isNew = !firstLoad.value && item.key !in knownKeys
                    ItemRow(
                        item = item,
                        checked = false,
                        isNew = isNew,
                        onDone = {
                            knownKeys.remove(item.key)
                            onComplete(item)
                        },
                        onDelete = {
                            haptics.soft()
                            knownKeys.remove(item.key)
                            onDelete(item)
                        },
                        swipeable = true,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            SideEffect {
                if (loaded) {
                    items.forEach { knownKeys.add(it.key) }
                    firstLoad.value = false
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(BottomInsets).padding(start = 24.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LineField(text, { text = it }, "Add item", Modifier.weight(1f), onSubmit = ::submit, testTag = "add_field")
            IconAction(Icons.Filled.Add, "Add item", ::submit, Modifier.testTag("add_button"))
        }
    }
}

// ---------------------------------------------------------------- completed

@Composable
fun CompletedScreen(items: List<Item>, onBack: () -> Unit, onUntick: (Item) -> Unit) {
    val c = LocalAppColors.current
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(TopInsets).padding(start = 8.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, Modifier.testTag("back"))
            Spacer(Modifier.width(4.dp))
            Text("Completed", style = MaterialTheme.typography.headlineMedium, color = c.text)
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().windowInsetsPadding(SideInsets)) {
            if (items.isEmpty()) {
                Text("Nothing ticked off yet.", style = MaterialTheme.typography.bodyLarge, color = c.secondary,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag("completed_empty"))
            }
            LazyColumn(
                Modifier.fillMaxSize().windowInsetsPadding(BottomInsets).testTag("completed_items"),
                contentPadding = PaddingValues(vertical = 16.dp),
            ) {
                items(items, key = { it.key }) { item ->
                    ItemRow(item, checked = true, isNew = false, onDone = { onUntick(item) }, onDelete = {},
                        swipeable = false, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- row

/**
 * One item. Unchecked: tapping the circle draws the tick, buzzes, then the row fades and
 * collapses and [onDone] fires. Checked: the tick erases, a light buzz, then [onDone].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemRow(
    item: Item,
    checked: Boolean,
    isNew: Boolean,
    onDone: () -> Unit,
    onDelete: () -> Unit,
    swipeable: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalAppColors.current
    val scale = LocalMotionScale.current
    val haptics = rememberHaptics()
    val tick = remember(item.key) { Animatable(if (checked) 1f else 0f) }
    var leaving by remember(item.key) { mutableStateOf(false) }
    val visible = remember(item.key) { MutableTransitionState(!isNew).apply { targetState = true } }

    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        if (checked) {
            tick.animateTo(0f, tween(scale.ms(240)))
            haptics.untick()
        } else {
            tick.animateTo(1f, tween(scale.ms(260)))
            haptics.complete()
        }
        delay(scale.ms(160).toLong())
        visible.targetState = false
    }
    LaunchedEffect(visible.isIdle, visible.currentState) {
        if (leaving && visible.isIdle && !visible.currentState) onDone()
    }

    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        enter = fadeIn(tween(scale.ms(220))) + slideInVertically(tween(scale.ms(260))) { it / 2 } +
            expandVertically(tween(scale.ms(220))),
        exit = fadeOut(tween(scale.ms(200))) + shrinkVertically(tween(scale.ms(260))),
    ) {
        val row: @Composable () -> Unit = {
            RowContent(item.text, tick.value, c.text, enabled = !leaving,
                label = if (checked) "Mark ${item.text} as not done" else "Mark ${item.text} as done") {
                leaving = true
            }
        }
        if (swipeable) {
            val dismiss = rememberSwipeToDismissBoxState(
                confirmValueChange = { v ->
                    if (v != SwipeToDismissBoxValue.Settled) { onDelete(); true } else false
                },
                positionalThreshold = { it * 0.4f },
            )
            SwipeToDismissBox(
                state = dismiss,
                backgroundContent = {
                    val start = dismiss.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd) {
                        Text("Delete", style = MaterialTheme.typography.labelLarge, color = c.secondary)
                    }
                },
            ) {
                Box(Modifier.fillMaxWidth().background(c.background)) { row() }
            }
        } else {
            row()
        }
    }
}

@Composable
private fun RowContent(
    text: String,
    progress: Float,
    color: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    label: String,
    onTap: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .pressScale(source)
                .clickable(source, indication = null, enabled = enabled, role = Role.Checkbox, onClick = onTap)
                .semantics { contentDescription = label }
                .testTag("circle_$text"),
            contentAlignment = Alignment.Center,
        ) {
            TickCircle(progress, color)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
    }
}
