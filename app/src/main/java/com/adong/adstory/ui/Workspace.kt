package com.adong.adstory.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.adong.adstory.R
import com.adong.adstory.Studio
import com.adong.adstory.writing.*
import kotlinx.coroutines.delay

@Composable
fun Workspace(vm: Studio, lib: Library) {
    val b = lib.current
    val s = b.active
    var page by remember { mutableStateOf<Page?>(null) }
    var pinned by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val open: (Page) -> Unit = {
        focus.clearFocus()
        page = it
    }
    val close: () -> Unit = { page = null }
    val t = s.trial
    val visible = t?.takeUnless { it.parked }
    val card = visible?.takeIf { !it.running || it.text.isNotEmpty() }
    val anchor = if (card != null) s.trialIndex(card) else -1
    val offline = vm.offlineSample
    val enabled = motion
    val list = key(s.id) { rememberLazyListState() }
    val activityMessage = vm.problem.ifBlank { vm.message }
    LaunchedEffect(vm.message) {
        val value = vm.message
        if (value.isNotBlank()) {
            delay(4200)
            if (vm.message == value) vm.alert("")
        }
    }
    LaunchedEffect(s.id) {
        val activeIndex = s.passages.indexOfFirst { it.id == s.pick.passageId }
        if (activeIndex > 0 && s.text.length > 500 && card == null)
            list.scrollToItem(activeIndex + 1)
    }
    LaunchedEffect(card?.run, anchor) {
        if (anchor < 0) return@LaunchedEffect
        // The first item is the chapter title. Reveal the start of the draft once,
        // without scrolling back to the top of a long passage or chasing each token.
        val index = anchor + 2
        withFrameNanos {}
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.find { it.index == index }
        if (
            !list.isScrollInProgress &&
                (item == null ||
                    item.offset + item.size > info.viewportEndOffset ||
                    item.offset < 0)
        ) {
            if (enabled) list.animateScrollToItem(index) else list.scrollToItem(index)
        }
    }
    BackHandler(page != null) { close() }
    Column(Modifier.fillMaxSize().widthIn(max = 800.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).touch { open(Page.Books) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.ic_adstory), "我的作品", Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    b.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), colors.onSurfaceVariant)
            }
            Glyph(Icons.Rounded.History, "历史") { open(Page.History) }
            Box(
                Modifier.heightIn(min = 48.dp).touch { open(Page.Materials) },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.background(colors.surfaceVariant, CircleShape)
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(17.dp))
                    Text("资料", fontSize = 14.sp)
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        var writing by remember(s.id) { mutableStateOf<String?>(null) }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            item(key = "title-" + s.id) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).touch { open(Page.Scenes) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            s.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            Icons.Rounded.ExpandMore,
                            null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    val n = remember(s.passages) { words(s.text) }
                    Text(
                        "$n 字 · " +
                            when {
                                vm.problem.isNotEmpty() -> "保存失败"
                                vm.saved -> "已保存"
                                else -> "保存中"
                            },
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            s.passages.forEachIndexed { index, p ->
                item(key = p.id) {
                    Column(Modifier.fillMaxWidth()) {
                        PassageEditor(vm, p, s, index) { active ->
                            if (active) writing = p.id else if (writing == p.id) writing = null
                        }
                        if (p.turns.isNotEmpty())
                            ThreadRow(vm, s, p, index == anchor, open) {
                                pinned = it
                                open(Page.Pin)
                            }
                        if (p.turns.isEmpty()) Spacer(Modifier.height(10.dp))
                    }
                }
                if (index == anchor && card != null) {
                    item(key = "trial-" + s.id) {
                        TrialCard(vm, s, card, open)
                    }
                }
            }
        }
        if (activityMessage.isNotEmpty()) {
            Row(
                Modifier.padding(horizontal = 12.dp)
                    .fillMaxWidth()
                    .background(colors.primaryContainer, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    activityMessage,
                    Modifier.weight(1f).padding(vertical = 8.dp),
                    color = colors.onPrimaryContainer,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (vm.problem.isNotBlank()) Action("重试") { vm.retrySave() }
                else if (activityMessage == "已写入正文")
                    Action("撤销", enabled = !vm.busy) {
                        focus.clearFocus()
                        s.history.firstOrNull()?.let(vm::restore)
                    }
                else if (activityMessage.contains("连接写作")) Action("设置") { open(Page.Preferences) }
                else Glyph(Icons.Rounded.Close, "关闭提示") { vm.alert("") }
            }
        }
        val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Box(
            Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 9.dp)
                .animateContentSize(
                    AsterSpring.motion(enabled && !imeOpen) { AsterSpring.editorial() },
                    alignment = Alignment.BottomCenter,
                )
        ) {
            key(s.id) {
                Dock(vm, b, s, offline, imeOpen && writing != null, open) {
                    focus.clearFocus()
                    keyboard?.hide()
                }
            }
        }
    }
    Panels(page, close) { destination ->
        StudioPanel(destination, vm, lib, pinned, open, close)
    }
}

@Composable
private fun PassageEditor(
    vm: Studio,
    p: Passage,
    s: Scene,
    index: Int,
    focusChanged: (Boolean) -> Unit,
) {
    val sel = s.pick.takeIf { it.passageId == p.id }
    var focused by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val state =
        remember(p.id) {
            TextFieldState(
                p.body,
                sel?.let { TextRange(it.from, it.to) } ?: TextRange(p.body.length),
            )
        }
    // Never write streaming output into the field currently owned by the IME.
    LaunchedEffect(p.body, sel, focused) {
        if (!focused) {
            val range = sel?.let { TextRange(it.from, it.to) }
            if (state.text.toString() != p.body || (range != null && state.selection != range)) {
                state.edit {
                    if (toString() != p.body) replace(0, length, p.body)
                    if (range != null) selection = range
                }
            }
        }
    }
    DisposableEffect(state) { onDispose { focusChanged(false) } }
    LaunchedEffect(state, focused) {
        if (focused)
            snapshotFlow {
                Triple(state.text.toString(), state.selection, state.composition != null)
            }
                .collect { (value, range, composing) ->
                    if (vm.scene.id == s.id) vm.type(p.id, value, range.start, range.end, composing)
                }
        else vm.endEdit()
    }
    val mark = colors.primary.copy(alpha = .16f)
    val fs = vm.settings.font
    val style = TextStyle(fontSize = fs.sp, lineHeight = (fs * 1.78f).sp, color = colors.onSurface)
    BasicTextField(
        state = state,
        textStyle = style,
        cursorBrush = SolidColor(colors.primary),
        modifier =
            Modifier.fillMaxWidth()
                .onFocusChanged {
                    focused = it.isFocused
                    focusChanged(focused)
                }
                .drawBehind {
                    val l = layout
                    if (
                        !focused &&
                            sel != null &&
                            sel.replacing &&
                            l != null &&
                            sel.end() <= l.layoutInput.text.length
                    ) {
                        drawPath(l.getPathForRange(sel.start(), sel.end()), mark)
                    }
                },
        onTextLayout = { layout = it() },
        decorator = { inner ->
            Box(Modifier.fillMaxWidth()) {
                if (state.text.isEmpty() && !focused)
                    Text(
                        if (index == 0) "写下第一句，或从下方给 AI 一点灵感…" else "接着写…",
                        style = style,
                        color = colors.onSurfaceVariant.copy(.68f),
                    )
                inner()
            }
        },
    )
}

@Composable
private fun ThreadRow(
    vm: Studio,
    s: Scene,
    p: Passage,
    locked: Boolean,
    open: (Page) -> Unit,
    pin: (String) -> Unit,
) {
    val rotation =
        animateFloatAsState(
            if (p.open) 90f else 0f,
            AsterSpring.motion(motion) { AsterSpring.jelly() },
            label = "讨论箭头",
        )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).touch { vm.toggle(p.id) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Hint("讨论 · ${p.turns.size} 轮")
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            if (p.open) "收起讨论" else "展开讨论",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = rotation.value },
        )
    }
    Reveal(p.open) {
        val line = colors.outlineVariant
        Column(
            Modifier.fillMaxWidth()
                .padding(start = 4.dp, bottom = 8.dp)
                .drawBehind { drawRect(line, size = size.copy(width = 1.5.dp.toPx())) }
                .padding(start = 13.dp)
        ) {
            p.turns.forEach { turn ->
                listOf("我" to turn.me, "AI" to turn.ai).forEach { (name, msg) ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
                        Text(
                            name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (name == "AI") colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.width(29.dp),
                        )
                        Text(
                            msg,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!locked && !vm.busy) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Action("继续讨论", mini = true) {
                        vm.focus(p.id, p.body.length, p.body.length)
                        vm.choose(true)
                    }
                    Action("固定要求", mini = true) {
                        vm.focus(p.id, p.body.length, p.body.length)
                        pin(p.turns.last().me)
                    }
                    Action("按此续写") {
                        vm.focus(p.id, p.body.length, p.body.length)
                        if (vm.scene.trial != null) open(Page.Range) else vm.write(true)
                    }
                }
            }
        }
    }
}
