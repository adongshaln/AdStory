package com.adong.adstory.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import com.adong.adstory.Studio
import com.adong.adstory.data.Server
import com.adong.adstory.writing.*

@Composable
fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    number: Boolean = false,
    lines: Int = 1,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        modifier.padding(vertical = 5.dp).fillMaxWidth(),
        label = { Text(label) },
        singleLine = lines == 1,
        minLines = lines,
        maxLines = if (lines == 1) 1 else 8,
        shape = RoundedCornerShape(14.dp),
        visualTransformation =
            if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions =
            KeyboardOptions(
                keyboardType =
                    when {
                        number -> KeyboardType.Number
                        secret -> KeyboardType.Password
                        else -> KeyboardType.Text
                    }
            ),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = colors.outlineVariant,
                focusedBorderColor = colors.primary,
            ),
    )
}

@Composable
private fun Toggle(label: String, on: Boolean, toggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).touch { toggle(!on) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Checkbox(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun Done(title: String = "保存", enabled: Boolean = true, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.End) {
        Action(title, solid = true, enabled = enabled, action = action)
    }
}

@Composable
fun StudioPanel(
    page: Page,
    vm: Studio,
    lib: Library,
    pinned: String,
    open: (Page) -> Unit,
    close: () -> Unit,
) {
    val b = lib.current
    val s = b.active
    when (page) {
        Page.Books -> {
            lib.books.forEach { work ->
                Item(
                    work.name,
                    listOfNotNull(
                            if (work.fan) work.source + "同人" else "原创",
                            work.active.title,
                            if (work.example) "示例" else null,
                            if (work.active.trial != null) "有试稿" else null,
                        )
                        .joinToString(" · "),
                    work.id == b.id,
                ) {
                    if (work.id != b.id) vm.changeBook(work.id)
                    close()
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Item("新建作品", "从一个念头或一句正文开始") { open(Page.Create) }
            Item("导入与导出", "导入文稿或原著，导出正文，备份作品") { open(Page.Backup) }
            Item("设置", "模型服务、配色、字号与减弱动态效果") { open(Page.Preferences) }
        }
        Page.Create -> {
            var name by rememberSaveable { mutableStateOf("") }
            var original by rememberSaveable { mutableStateOf("") }
            var edition by rememberSaveable { mutableStateOf("") }
            var idea by rememberSaveable { mutableStateOf("") }
            var mode by rememberSaveable { mutableIntStateOf(0) }
            Segments(listOf("原创", "同人"), mode, Modifier.fillMaxWidth()) { mode = it }
            Field("作品名（可稍后命名）", name) { name = it }
            if (mode == 1) {
                Field("原作名称", original) { original = it }
                Field("原作版本或译本", edition) { edition = it }
                Hint("试写前先查原作。可在本场资料中补充原文。")
            }
            Field("现在想写什么？", idea, lines = 3) { idea = it }
            Done("开始写作", mode == 0 || original.isNotBlank()) {
                vm.addBook(
                    Book(
                        name = name.trim().ifBlank { "未命名作品" },
                        source = if (mode == 0) "" else original.trim(),
                        edition = if (mode == 0) "" else edition,
                        scenes = listOf(Scene(direction = idea)),
                    )
                )
                close()
            }
        }
        Page.Scenes -> {
            b.scenes.forEach { chapter ->
                Item(chapter.title, chapter.text.take(38).ifBlank { "尚未落笔" }, chapter.id == s.id) {
                    if (chapter.id != s.id) vm.changeScene(chapter.id)
                    close()
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            var title by remember(s.id) { mutableStateOf("") }
            Field("场景名称", title) { title = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Action("重命名当前场景", enabled = title.isNotBlank()) {
                    vm.edit(vm.scene.copy(title = title.trim()))
                    close()
                }
                Action("新建场景", solid = true) {
                    vm.addScene(title.trim())
                    close()
                }
            }
        }
        Page.History -> {
            var index by remember { mutableIntStateOf(-1) }
            val old = s.history.getOrNull(index)
            if (old != null) {
                Hint("恢复后会保留当前版本。")
                SelectionContainer {
                    Text(
                        old.passages.joinToString("\n\n") { it.body }.ifBlank { "空白场景" },
                        Modifier.padding(vertical = 12.dp),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Action("返回") { index = -1 }
                    Action("恢复此版", solid = true, enabled = !vm.busy) {
                        vm.restore(old)
                        close()
                    }
                }
            } else {
                Hint("最近 24 次改稿，恢复时会保留原版本。")
                if (s.history.isEmpty()) Label("还没有历史版本")
                s.history.forEachIndexed { i, v ->
                    val time =
                        java.text
                            .SimpleDateFormat("MM-dd  HH:mm", java.util.Locale.CHINA)
                            .format(java.util.Date(v.time))
                    Item(
                        time + " · " + v.reason,
                        v.passages.joinToString(" ") { it.body }.takeLast(48).ifBlank { "空白场景" },
                    ) {
                        index = i
                    }
                }
            }
        }
        Page.Range -> {
            if (s.trial != null) {
                Label("已有暂存试稿")
                Hint("先处理这份试稿，再开始新的试写。")
                Done("打开试稿") {
                    vm.edit(s.copy(trial = s.trial.copy(parked = false)))
                    close()
                }
            } else {
                val p = s.active
                Item("选中最后一段", p.body.substringAfterLast('\n').take(64)) {
                    vm.focus(p.id, (p.body.lastIndexOf('\n') + 1), p.body.length)
                    close()
                }
                Item("改写当前正文块", p.body.take(42)) {
                    vm.focus(p.id, 0, p.body.length)
                    close()
                }
                Item("在本场末尾续写") {
                    val last = s.passages.last()
                    vm.focus(last.id, last.body.length, last.body.length)
                    close()
                }
                if (s.pick.replacing)
                    Item("取消选区") {
                        vm.focus(p.id, s.pick.end(), s.pick.end())
                        close()
                    }
            }
        }
        Page.Ideas -> {
            val ideas =
                if (b.fan) listOf("用原作人物惯有的口吻，把一个请求藏在斗嘴里。", "从在场人物注意到的一件小物入手，暂不揭底。")
                else listOf("把寻找的人与被寻找的人对调。", "用一阵声音改变人物的下一步行动。")
            ideas.forEach { idea ->
                Item(idea, "填入指令") {
                    vm.edit(s.copy(chat = false, direction = idea))
                    close()
                }
            }
            Item("聊聊这一场", "只讨论，不改正文") {
                vm.edit(s.copy(chat = true, ask = "这一场人物最想要什么？给我两个有意思的切入点，不要剧透。"))
                close()
            }
        }
        Page.Materials -> Materials(vm, b, s, open, close)
        Page.Preferences -> Preferences(vm, close)
        Page.Backup -> Files(vm, b, close)
        Page.Preset,
        Page.Pin -> Presets(vm, b, s, if (page == Page.Pin) pinned else null, close)
    }
}

@Composable
private fun Materials(vm: Studio, b: Book, s: Scene, open: (Page) -> Unit, close: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var name by remember(b.id) { mutableStateOf(b.name) }
    var people by remember(b.id) { mutableStateOf(b.people) }
    var clues by remember(s.id) { mutableStateOf(s.notes) }
    var terms by remember(b.id) { mutableStateOf(b.searchTerms) }
    Segments(listOf("依据", "人物", "线索"), tab, Modifier.fillMaxWidth()) { tab = it }
    when (tab) {
        0 -> {
            if (b.fan) {
                Label("《${b.source}》 · ${b.edition.ifBlank{"未指定版本"}}")
                if (vm.offlineSample) Hint("当前示例使用预置原文。连接写作服务后可检索本机资料与网页。", true)
                Field("公开检索词", terms) { terms = it }
                Hint("联网仅发送原作名、版本和这里的检索词，不发送私稿。")
                val refs =
                    s.trial?.references?.takeIf { it.isNotEmpty() }
                        ?: s.evidence.ifEmpty {
                            if (b.id == "example-fan") listOf(classic) else emptyList()
                        }
                if (refs.isEmpty()) Hint("试写时核查原著。可以先导入原文。")
                val uris = LocalUriHandler.current
                refs
                    .map { it.facts }
                    .distinct()
                    .filter(String::isNotBlank)
                    .forEach {
                        Label("原著事实")
                        Text(it)
                    }
                refs
                    .map { it.style }
                    .distinct()
                    .filter(String::isNotBlank)
                    .forEach {
                        Label("文风观察")
                        Text(it)
                    }
                refs.forEach { ref ->
                    Item(ref.title, ref.excerpt.take(140)) {
                        if (ref.origin.startsWith("https://"))
                            runCatching { uris.openUri(ref.origin) }
                                .onFailure { vm.alert("无法打开链接") }
                    }
                }
                Item("导入原著", "UTF-8 纯文本或 Markdown") { open(Page.Backup) }
            } else {
                Label("原创作品")
                Hint("采用本场前后文、已采纳的文字、人物与线索。")
            }
            Field("作品名", name) { name = it }
        }
        1 -> {
            Label(if (b.fan) "人物关系与本作改编" else "人物与世界设定")
            Field("全书有效", people, lines = 5) { people = it }
            Hint("写下人物称呼、关系和不能改变的设定。想留到以后的秘密请标明谁还不知道。")
        }
        2 -> {
            Label("本场线索")
            Field("已发生的事、知情范围和未解问题", clues, lines = 4) { clues = it }
            if (s.text.isNotEmpty()) {
                Label("最近的正文")
                Text(s.text.takeLast(170))
            }
        }
    }
    Done("保存资料", enabled = !vm.busy) {
        vm.update(
            vm.book
                .copy(
                    name = name.trim().ifEmpty { b.name },
                    people = people,
                    searchTerms = terms.trim(),
                )
                .update(vm.scene.copy(notes = clues))
        )
        close()
    }
}

@Composable
private fun Preferences(vm: Studio, close: () -> Unit) {
    var config by remember { mutableStateOf(vm.settings) }
    Label("外观")
    val themes = listOf("跟随系统", "浅色", "深色")
    Segments(themes, themes.indexOf(config.appearance), Modifier.fillMaxWidth()) {
        config = config.copy(appearance = themes[it])
    }
    Toggle("减弱动态效果", config.reduce) { config = config.copy(reduce = it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("正文 ${config.font} sp")
        Slider(
            value = config.font.toFloat(),
            onValueChange = { config = config.copy(font = it.toInt()) },
            colors =
                SliderDefaults.colors(
                    inactiveTrackColor = colors.surfaceVariant,
                    activeTickColor = colors.onPrimary,
                ),
            valueRange = 15f..23f,
            steps = 7,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
        )
    }
    Label("写作模型")
    Hint("Chat Completions 流式接口。填写包含 /v1 的服务根地址。")
    ServerFields(config.writer) { config = config.copy(writer = it) }
    Label("联网搜索")
    Hint("Responses 联网搜索接口。留空时沿用写作服务。")
    ServerFields(config.search) { config = config.copy(search = it) }
    Hint("调用在线写作服务会发送本次选用的文段和资料。密钥单独加密保存在本机，不写入作品备份。")
    val issue =
        listOf(config.writer, config.search).any {
            (it.model.isBlank() != it.base.isBlank()) || it.base.isBlank() && it.key.isNotBlank()
        }
    if (issue) Text("请同时填写服务地址与模型名", color = colors.error)
    Done("保存设置", !issue) {
        vm.configure(config)
        close()
    }
}

@Composable
private fun ServerFields(s: Server, change: (Server) -> Unit) {
    Field("服务地址", s.base) { change(s.copy(base = it.trim())) }
    Field("模型名", s.model) { change(s.copy(model = it.trim())) }
    Field("API 密钥", s.key, secret = true) { change(s.copy(key = it.trim())) }
}

@Composable
private fun Files(vm: Studio, b: Book, close: () -> Unit) {
    var type by rememberSaveable { mutableStateOf("") }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                vm.input(uri, type)
                close()
            }
        }
    val create =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
            uri ->
            if (uri != null) {
                vm.output(uri, false)
                close()
            }
        }
    val backup =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri != null) {
                vm.output(uri, true)
                close()
            }
        }
    fun read(kind: String) {
        type = kind
        pick.launch(arrayOf("text/*", "application/json", "application/octet-stream"))
    }
    Label("《${b.name}》")
    Item("导出正文", "TXT · 只包含章节标题和正式正文") { create.launch(b.name + ".txt") }
    Item("备份当前作品", "JSON · 含稿件、讨论、版本和资料，请妥善保存") { backup.launch(b.name + ".adstory.json") }
    if (b.fan) Item("导入原著资料", "本作品使用的 UTF-8 原文，供同人写作前检索") { read("source") }
    HorizontalDivider(color = colors.outlineVariant)
    Item("导入为新作品", "UTF-8 TXT 或 Markdown，长文每一万字符分段") { read("book") }
    Item("恢复作品备份", "保留现有作品，导入为副本") { read("backup") }
}
