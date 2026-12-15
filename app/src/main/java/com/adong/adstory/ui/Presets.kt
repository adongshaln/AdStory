package com.adong.adstory.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.adong.adstory.Studio
import com.adong.adstory.writing.*

@Composable
private fun Choose(label: String, values: List<String>, value: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Label(label) }
        Box {
            Row(
                Modifier.heightIn(min = 44.dp)
                    .touch { expanded = true }
                    .background(colors.background, RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(value, color = colors.primary, fontSize = 14.sp)
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = colors.primary)
            }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                values.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(opt) },
                        onClick = {
                            change(opt)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Tick(label: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).touch(action = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Hint(label)
    }
}

@Composable
fun Presets(vm: Studio, b: Book, s: Scene, pinned: String?, close: () -> Unit) {
    val used = s.trial?.takeIf { it.stage == Stage.Ready && !it.parked && pinned == null }
    var rows by remember { mutableStateOf(used?.rules ?: b.rulesFor(s)) }
    var idx by remember {
        mutableIntStateOf(
            if (pinned != null) 1 else if (s.once != Rules(revision = s.once.revision)) 2 else 1
        )
    }
    var preview by remember { mutableStateOf(used != null) }
    var discuss by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf(pinned.orEmpty()) }
    var stage by remember { mutableIntStateOf(if (pinned == null) 2 else 0) }
    val r = rows[idx]
    val refs = used?.references ?: if (b.id == "example-fan") listOf(classic) else emptyList()
    val compiled = plan(rows, used?.pick?.replacing ?: s.pick.replacing, refs)
    fun update(value: Rules) {
        rows = rows.toMutableList().also { it[idx] = value }
    }
    val error =
        rows.mapIndexedNotNull { i, x -> x.error()?.let { scopes[i] + " · " + it } }.firstOrNull()
    if (stage == 0) {
        Label("从讨论中选择一句")
        s.active.turns.forEach { turn ->
            Item("我", turn.me) {
                pin = turn.me
                stage = 1
            }
            Item("AI", turn.ai) {
                pin = turn.ai
                stage = 1
            }
        }
        return
    }
    if (stage == 1) {
        Segments(scopes, idx, Modifier.fillMaxWidth()) { idx = it }
        Field("确认要固定的内容", pin, lines = 3) { pin = it }
        Action("填入" + scopes[idx], solid = true, enabled = pin.isNotBlank()) {
            update(
                r.copy(
                    enabled = true,
                    extra =
                        listOf(r.extra.trim(), pin.trim())
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString("\n"),
                )
            )
            stage = 2
        }
        return
    }
    if (preview) {
        if (used == null)
            Segments(listOf("生成正文", "讨论"), if (discuss) 1 else 0, Modifier.fillMaxWidth()) {
                discuss = it == 1
            }
        if (discuss) {
            Label("仅讨论当前场景")
            Text("本次不注入小说字数、正文文风或附加提示词。讨论不会消耗仅本次要求。")
        } else {
            Label(if (used == null) "预览注入内容" else "本稿使用的要求")
            Hint(compiled.lengthLabel + " · " + compiled.style, true)
            if (used != null) Hint(compiled.measure(used.text))
            Text(
                compiled.preview().ifBlank { "没有启用附加要求" },
                Modifier.padding(vertical = 12.dp),
                lineHeight = 25.sp,
            )
        }
    } else {
        Segments(scopes, idx, Modifier.fillMaxWidth()) { idx = it }
        Spacer(Modifier.height(10.dp))
        Hint(listOf("本作品的默认要求，每次写正文时使用。", "仅对「${s.title}」生效。", "下一次试写生效，讨论和查证不消耗。")[idx])
        Spacer(Modifier.height(10.dp))
        val inherit = if (idx > 0) listOf("继承") else emptyList()
        val parent = plan(rows.take(idx), false, refs)
        Choose("字数要求", inherit + listOf("指定范围", "不限字数"), r.length) { update(r.copy(length = it)) }
        if (r.length == "继承") Hint("沿用 · " + parent.lengthLabel)
        if (r.length == "指定范围") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Field(
                    "最少",
                    r.min.takeIf { it > 0 }?.toString().orEmpty(),
                    Modifier.weight(1f),
                    number = true,
                ) {
                    update(r.copy(min = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0))
                }
                Text("至")
                Field(
                    "最多",
                    r.max.takeIf { it > 0 }?.toString().orEmpty(),
                    Modifier.weight(1f),
                    number = true,
                ) {
                    update(r.copy(max = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0))
                }
                Text("字")
            }
            Tick("选段改写也使用这个字数范围", r.rewrite) { update(r.copy(rewrite = !r.rewrite)) }
        }
        Spacer(Modifier.height(8.dp))
        val styles = if (b.fan) listOf("跟随原著") else emptyList()
        Choose("文风", inherit + styles + listOf("克制白描", "对白为主", "自定义", "不限文风"), r.style) {
            update(r.copy(style = it))
        }
        if (r.style == "继承") Hint("沿用 · " + parent.style)
        if (r.style == "跟随原著") Hint(refs.firstOrNull()?.style ?: "查证原著后提炼叙事语气和人物口吻")
        if (r.style == "自定义") Field("文风描述", r.custom, lines = 2) { update(r.copy(custom = it)) }
        Spacer(Modifier.height(12.dp))
        Choose("附加提示词", listOf("上下文之前", "原文附近", "指令之后"), r.position) {
            update(r.copy(position = it))
        }
        Field("视角、称呼、停笔要求…", r.extra, lines = 2) { update(r.copy(extra = it)) }
        Tick("启用这条提示词", r.enabled) { update(r.copy(enabled = !r.enabled)) }
        if (error != null) Text(error, color = colors.error)
    }
    HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(vertical = 9.dp))
    if (used != null) Action("返回试稿", action = close)
    else
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Action(if (preview) "返回编辑" else "预览注入内容", enabled = error == null) {
                preview = !preview
            }
            Action("保存预设", solid = true, enabled = error == null) {
                vm.saveRules(rows)
                close()
            }
        }
}
