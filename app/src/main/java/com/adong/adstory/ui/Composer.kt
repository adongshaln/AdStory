package com.adong.adstory.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.adong.adstory.Studio
import com.adong.adstory.writing.*

@Composable
fun Dock(
    vm: Studio,
    b: Book,
    s: Scene,
    offline: Boolean,
    compact: Boolean,
    open: (Page) -> Unit,
    clear: () -> Unit,
) {
    val t = s.trial?.takeUnless { it.parked }
    var note by remember(t?.run) { mutableStateOf("") }
    if (vm.discussing || t?.running == true) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
            Spacer(Modifier.width(9.dp))
            val stage =
                when (t?.stage) {
                    Stage.Searching -> "正在查原作"
                    Stage.Checking -> "核对文风与事实"
                    Stage.Writing -> "正在试写 · ${words(t.text)} 字"
                    else -> "正在讨论"
                }
            Box(Modifier.weight(1f)) { Hint(stage, true) }
            if (b.fan) Action("依据", mini = true) { open(Page.Materials) }
            Action("叫停", Icons.Rounded.Stop, solid = true) { vm.cancel() }
        }
        return
    }
    if (t != null) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            if (t.stage == Stage.Paused) {
                BasicTextField(
                    note,
                    { note = it },
                    Modifier.fillMaxWidth().padding(8.dp),
                    maxLines = 3,
                    cursorBrush = SolidColor(colors.primary),
                    textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                    decorationBox = { inner ->
                        Box {
                            if (note.isEmpty()) Hint("补充要求，保留已写的部分…")
                            inner()
                        }
                    },
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Action("写作依据", Icons.AutoMirrored.Rounded.MenuBook, mini = true) {
                    open(Page.Materials)
                }
                when (t.stage) {
                    Stage.Paused -> {
                        if (t.text.isNotBlank())
                            Action("保留这段", mini = true) {
                                vm.edit(s.copy(trial = t.copy(stage = Stage.Ready, error = "")))
                            }
                        Action("继续写", solid = true) {
                            clear()
                            vm.resume(note)
                        }
                    }
                    Stage.Blocked,
                    Stage.Failed -> {
                        Action("先讨论", mini = true) {
                            vm.edit(
                                s.copy(
                                    chat = true,
                                    trial = if (t.text.isBlank()) null else t.copy(parked = true),
                                )
                            )
                        }
                        Action("重试", solid = true) { vm.resume() }
                    }
                    else ->
                        Action("调整指令", Icons.Rounded.Tune, mini = true) {
                            vm.edit(s.copy(trial = t.copy(parked = true)))
                        }
                }
            }
        }
        return
    }
    if (compact) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Action("预设", Icons.Rounded.Tune, mini = true) { open(Page.Preset) }
            Action("讨论", Icons.Rounded.Forum, mini = true) {
                vm.choose(true)
                clear()
            }
            Action(
                if (s.pick.replacing) "改写选段" else "共创",
                Icons.Rounded.AutoAwesome,
                solid = true,
            ) {
                vm.choose(false)
                clear()
            }
        }
        return
    }
    val rules =
        remember(b.rules, s.rules, s.once, s.pick.replacing) {
            plan(b.rulesFor(s), s.pick.replacing)
        }
    var focused by remember { mutableStateOf(false) }
    val corner by
        animateDpAsState(
            if (focused) 23.dp else 18.dp,
            AsterSpring.motion(motion) { AsterSpring.spatial() },
            label = "指令框轮廓",
        )
    val stroke by
        animateColorAsState(
            if (focused) colors.primary else colors.primary.copy(alpha = .34f),
            AsterSpring.motion(motion) { AsterSpring.editorial() },
            label = "指令框聚焦",
        )
    val input = if (s.chat) s.ask else s.direction
    val actionName =
        when {
            s.pick.replacing -> "改写"
            s.text.isBlank() -> "开篇"
            s.pick.start() < s.active.body.length -> "插写"
            else -> "续写"
        }
    Column {
        if (s.trial != null)
            Item("继续处理试稿", "${words(s.trial.text)} 字 · 已暂存") {
                vm.edit(s.copy(trial = s.trial.copy(parked = false)))
            }
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 44.dp)
                .touch { open(Page.Preset) }
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp), tint = colors.primary)
            Text(
                "正文预设",
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            Hint("${rules.lengthLabel} · ${rules.style}")
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                Modifier.size(16.dp),
                tint = colors.onSurfaceVariant,
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(corner), ambientColor = colors.primary.copy(.12f))
                .background(colors.surface, RoundedCornerShape(corner))
                .border(1.dp, stroke, RoundedCornerShape(corner))
                .padding(horizontal = 13.dp)
                .padding(top = 2.dp, bottom = 10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val target =
                    when {
                        s.pick.replacing ->
                            "已选 ${words(s.active.body.substring(s.pick.start(),s.pick.end()))} 字"
                        s.text.isBlank() -> "场景开头"
                        s.pick.end() == s.active.body.length -> "段落末尾"
                        else -> "光标处"
                    }
                Row(
                    Modifier.heightIn(min = 42.dp).touch { open(Page.Range) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).height(14.dp).background(colors.primary, CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Hint(target, true)
                    Icon(
                        Icons.Rounded.ExpandMore,
                        null,
                        Modifier.size(16.dp),
                        tint = colors.primary,
                    )
                }
                Spacer(Modifier.weight(1f))
                Action(
                    if (b.fan) "原作依据" else "本作资料",
                    Icons.AutoMirrored.Rounded.MenuBook,
                    mini = true,
                ) {
                    open(Page.Materials)
                }
            }
            BasicTextField(
                input,
                { text ->
                    val now = vm.scene
                    vm.edit(if (now.chat) now.copy(ask = text) else now.copy(direction = text))
                },
                Modifier.fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .padding(vertical = 3.dp),
                textStyle =
                    TextStyle(fontSize = 16.sp, lineHeight = 25.sp, color = colors.onSurface),
                minLines = if (focused) 2 else 1,
                maxLines = 4,
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { inner ->
                    Box(Modifier.heightIn(min = if (focused) 54.dp else 42.dp)) {
                        if (input.isEmpty())
                            Text(
                                if (s.chat) "继续讨论这一段…" else "这一场，你想怎么写？",
                                fontSize = 16.sp,
                                color = colors.onSurfaceVariant.copy(.77f),
                            )
                        inner()
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Segments(listOf(actionName, "讨论"), if (s.chat) 1 else 0, Modifier.width(120.dp)) {
                    vm.choose(it == 1)
                }
                Spacer(Modifier.weight(1f))
                Glyph(Icons.Rounded.Lightbulb, "找灵感") { open(Page.Ideas) }
                Action(
                    if (s.chat) "发送" else "试写",
                    if (s.chat) null else Icons.Rounded.AutoAwesome,
                    solid = true,
                    enabled = !s.chat || input.isNotBlank(),
                ) {
                    clear()
                    if (s.chat) vm.discuss()
                    else if (s.trial != null) open(Page.Range) else vm.write()
                }
            }
        }
        if (offline)
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp)) {
                Text("示例作品 · 本地演示", fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
    }
}

@Composable
fun TrialCard(vm: Studio, s: Scene, t: Trial, open: (Page) -> Unit) {
    val focus = LocalFocusManager.current
    val line = colors.primary
    val ready = t.stage == Stage.Ready
    val conflict = s.conflict(t)
    var confirm by remember(t.run) { mutableStateOf(false) }
    val p =
        remember(t.rules, t.pick.replacing, t.references) {
            plan(t.rules, t.pick.replacing, t.references)
        }
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(4.dp, 15.dp, 15.dp, 4.dp))
            .background(colors.surface)
            .drawBehind { drawRect(line, size = size.copy(width = 3.dp.toPx())) }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (t.stage) {
                    Stage.Paused -> "已叫停"
                    Stage.Blocked -> "需要原作依据"
                    Stage.Failed -> "请求未完成"
                    else -> if (t.pick.replacing) "改写试稿" else "续写试稿"
                },
                color = line,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (!t.running)
                Action("暂存", mini = true) { vm.edit(s.copy(trial = t.copy(parked = true))) }
        }
        if (t.error.isNotBlank()) Text(t.error, color = colors.error, fontSize = 14.sp)
        if (ready) {
            BasicTextField(
                t.text,
                { updated -> vm.edit(s.copy(trial = t.copy(text = updated))) },
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                textStyle =
                    TextStyle(fontSize = 16.sp, lineHeight = 27.sp, color = colors.onSurface),
                cursorBrush = SolidColor(line),
            )
        } else if (t.text.isNotEmpty()) Text(t.text, fontSize = 16.sp, lineHeight = 27.sp)
        if (ready)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).touch { open(Page.Preset) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Hint(p.measure(t.text), true)
                Spacer(Modifier.weight(1f))
                Hint("本稿要求 ›", true)
            }
        if (conflict && !t.running) {
            Text("原段已改变。请先选定新的插入或替换位置。", color = colors.error, fontSize = 14.sp)
            Action(if (s.pick.replacing) "改为当前选段" else "改为当前光标") {
                vm.edit(s.copy(trial = t.copy(original = s.active.body, pick = s.pick)))
            }
        }
        if (!t.running) {
            HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Action(if (confirm) "确认放弃" else "放弃", mini = true) {
                    if (confirm) vm.edit(s.copy(trial = null)) else confirm = true
                }
                if (ready) {
                    Action("换一版", mini = true) { vm.retryVariant() }
                    Action(
                        if (t.pick.replacing) "替换选段" else "插入正文",
                        solid = true,
                        enabled = !conflict && t.text.isNotBlank(),
                    ) {
                        focus.clearFocus()
                        vm.adopt()
                    }
                } else Action("查看资料", mini = true) { open(Page.Materials) }
            }
            if (t.previous.isNotEmpty())
                Action("切换已有候选 · ${t.previous.size+1}", mini = true) {
                    vm.edit(
                        s.copy(
                            trial =
                                t.copy(
                                    text = t.previous.first(),
                                    previous = t.previous.drop(1) + t.text,
                                    stage = Stage.Ready,
                                    error = "",
                                )
                        )
                    )
                }
        }
    }
}
