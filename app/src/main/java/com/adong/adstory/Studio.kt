package com.adong.adstory

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adong.adstory.data.*
import com.adong.adstory.providers.Gateway
import com.adong.adstory.writing.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

class Studio(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val prefs = Prefs(app)
    private val gateway = Gateway()
    private val saves = Channel<Library>(Channel.CONFLATED)
    private val contents = MutableStateFlow<Library?>(null)
    val library = contents.asStateFlow()
    var settings by mutableStateOf(Settings())
        private set

    var saved by mutableStateOf(false)
        private set

    var problem by mutableStateOf("")
        private set

    var message by mutableStateOf("")
        private set

    var discussing by mutableStateOf(false)
        private set

    private var active: Job? = null
    private var editing: String? = null

    val book
        get() = contents.value!!.current

    val scene
        get() = book.active

    val busy
        get() = discussing || scene.trial?.running == true

    val offlineSample
        get() = book.example && !settings.writer.ready

    init {
        viewModelScope.launch {
            try {
                settings =
                    runCatching { prefs.load() }
                        .getOrElse {
                            message = "无法读取模型配置，请重新连接"
                            Settings()
                        }
                commit(store.load())
            } catch (e: Exception) {
                problem = "无法读取作品，未覆盖本机存档。" + friendly(e)
            }
        }
        viewModelScope.launch {
            for (snapshot in saves) {
                try {
                    withContext(NonCancellable) { store.save(snapshot) }
                    if (contents.value === snapshot) {
                        saved = true
                        problem = ""
                    }
                } catch (e: Exception) {
                    problem = "未能保存，请备份文稿。" + friendly(e)
                }
                delay(175)
            }
        }
    }

    private fun friendly(e: Throwable): String =
        when (e) {
            is IOException -> "连接已中断，请检查网络和服务地址"
            is kotlinx.serialization.SerializationException -> "返回的格式不正确，请检查接口与资料"
            else -> (e.message ?: "操作未完成").take(220)
        }

    private fun commit(lib: Library) {
        if (contents.value == lib) return
        contents.value = lib
        saved = false
        saves.trySend(lib)
    }

    fun retrySave() {
        contents.value?.let { saves.trySend(it) }
    }

    fun onStop() {
        retrySave()
    }

    fun update(b: Book) {
        commit(contents.value!!.replace(b))
    }

    fun edit(s: Scene) {
        if (message == "已写入正文" && s.history !== scene.history) message = ""
        update(book.update(s))
    }

    fun alert(value: String) {
        message = value
    }

    fun configure(p: Settings) {
        viewModelScope.launch {
            try {
                prefs.save(p)
                settings = p
                message = "设置已保存"
            } catch (e: Exception) {
                message = "配置未保存，请检查本机密钥"
            }
        }
    }

    fun focus(pid: String, from: Int, to: Int) {
        val p = scene.passages.find { it.id == pid } ?: return
        edit(
            scene.copy(
                pick = Pick(pid, from.coerceIn(0, p.body.length), to.coerceIn(0, p.body.length))
            )
        )
    }

    fun type(pid: String, text: String, from: Int, to: Int, composing: Boolean) {
        val s = scene
        val p = s.passages.find { it.id == pid } ?: return
        if (text == p.body) {
            focus(pid, from, to)
            return
        }
        val v = if (editing == pid) s else s.snapshot("手改前")
        editing = pid
        edit(
            v.changePassage(pid) {
                    it.copy(body = text, open = it.open && (composing || text.isBlank()))
                }
                .copy(pick = Pick(pid, from, to))
        )
    }

    fun endEdit() {
        editing = null
    }

    fun toggle(pid: String) {
        edit(scene.changePassage(pid) { it.copy(open = !it.open) })
    }

    fun changeBook(id: String) {
        cancel()
        editing = null
        message = ""
        commit(contents.value!!.copy(currentId = id))
    }

    fun addBook(b: Book) {
        cancel()
        editing = null
        commit(Library(listOf(b) + contents.value!!.books, b.id))
    }

    fun changeScene(id: String) {
        cancel()
        editing = null
        message = ""
        update(book.copy(activeId = id))
    }

    fun addScene(title: String) {
        cancel()
        editing = null
        message = ""
        val new = Scene(title = title.ifBlank { "场景 ${book.scenes.size+1}" })
        update(book.copy(scenes = book.scenes + new, activeId = new.id))
    }

    fun saveRules(rows: List<Rules>) {
        val next =
            rows.zip(book.rulesFor(scene)) { row, old ->
                if (row == old) old else row.copy(revision = uid())
            }
        update(book.copy(rules = next[0]).update(scene.copy(rules = next[1], once = next[2])))
    }

    fun choose(mode: Boolean) {
        edit(scene.copy(chat = mode))
    }

    fun cancel() {
        active?.cancel()
        active = null
        discussing = false
        val t = scene.trial ?: return
        if (t.running) {
            edit(scene.copy(trial = if (t.text.isEmpty() && !t.started) null else t.paused()))
            if (!t.started) message = "已叫停，写作要求已保留"
        }
    }

    private fun mutate(run: String, block: (Trial) -> Trial) {
        val t = scene.trial ?: return
        if (t.run == run) edit(scene.copy(trial = block(t)))
    }

    fun discuss() {
        if (busy) return
        val b = book
        val s = scene
        val target = s.pick.passageId
        val input = s.ask.trim()
        if (input.isEmpty()) return
        if (!offlineSample && !settings.writer.ready) {
            message = "请先连接写作模型"
            return
        }
        val local = offlineSample
        discussing = true
        active = viewModelScope.launch {
            try {
                val reply =
                    if (local) {
                        delay(360)
                        if (b.fan) "不妨让八戒拿化斋打赌。只要赌期定在明日，他就有了等师兄回来的理由。"
                        else "让她亲手贴上哥哥的寻人启事，风一吹，露出底下那张。失踪的人竟是她自己。"
                    } else
                        buildString {
                            gateway.write(settings.writer, discussion(b, s, input)).collect {
                                append(it)
                            }
                        }
                            .trim()
                ensureActive()
                if (scene.id == s.id) {
                    val now =
                        scene.changePassage(target) {
                            it.copy(turns = it.turns + Turn(input, reply), open = true)
                        }
                    edit(now.copy(ask = if (now.ask == s.ask) "" else now.ask))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = friendly(e)
            } finally {
                if (isActive) discussing = false
            }
        }
    }

    fun write(fromDiscussion: Boolean = false) {
        if (busy) return
        val s = scene
        val p = s.active
        val target = if (fromDiscussion) Pick(p.id, p.body.length, p.body.length) else s.pick
        val prompt =
            if (fromDiscussion)
                p.turns.takeLast(5).joinToString("\n") { "作者：${it.me}\n可参考的建议：${it.ai}" } +
                    "\n根据这次讨论试写，未确定的推测保留悬念。" +
                    s.direction
            else s.direction
        val t =
            Trial(
                pick = target,
                original = p.body,
                prompt = prompt,
                rules = book.rulesFor(s),
                stage = Stage.Searching,
            )
        start(t)
    }

    fun resume(extra: String = "") {
        val t = scene.trial ?: return
        if (scene.conflict(t)) {
            message = "目标已改变，请先确认位置"
            return
        }
        start(
            t.copy(
                run = uid(),
                prompt = if (extra.isBlank()) t.prompt else t.prompt + "\n追加要求：" + extra,
            )
        )
    }

    fun retryVariant() {
        val t = scene.trial ?: return
        if (scene.conflict(t)) {
            message = "目标已改变，请先确认位置"
            return
        }
        start(
            t.copy(
                run = uid(),
                previous = (listOf(t.text) + t.previous).take(6),
                text = "",
                prompt = t.prompt + "\n用另一种写法，保持剧情条件。",
            )
        )
    }

    private fun start(base: Trial) {
        if (busy) return
        val b = book
        val s = scene
        val local = offlineSample
        val cfg = settings
        if (!local && !cfg.writer.ready) {
            message = "请先连接写作模型"
            return
        }
        val id = base.run
        editing = null
        edit(
            s.copy(
                chat = false,
                trial =
                    base.copy(
                        stage = if (b.fan) Stage.Searching else Stage.Writing,
                        error = "",
                        parked = false,
                    ),
            )
        )
        active = viewModelScope.launch {
            try {
                val refs =
                    if (!b.fan) emptyList()
                    else if (local) {
                        delay(500)
                        mutate(id) { it.copy(stage = Stage.Checking) }
                        delay(550)
                        listOf(classic)
                    } else {
                        val imported =
                            store.lookup(b, b.searchTerms + " " + s.active.body.takeLast(90))
                        val localRefs = (imported + s.evidence).distinctBy { it.excerpt }.take(5)
                        val query =
                            listOf(b.source, b.edition, b.searchTerms, "原文").joinToString(" ")
                        val search = cfg.search.takeIf { it.ready } ?: cfg.writer
                        val found = localRefs.ifEmpty { gateway.search(search, query) }
                        mutate(id) { it.copy(stage = Stage.Checking, references = found) }
                        try {
                            gateway.verify(cfg.writer, b, found)
                        } catch (e: IllegalArgumentException) {
                            if (localRefs.isEmpty()) throw e
                            mutate(id) { it.copy(stage = Stage.Searching) }
                            val web = gateway.search(search, query)
                            mutate(id) { it.copy(stage = Stage.Checking) }
                            gateway.verify(cfg.writer, b, web)
                        }
                    }
                ensureActive()
                mutate(id) { it.copy(stage = Stage.Writing, references = refs, basis = b.people) }
                val t = scene.trial?.takeIf { it.run == id } ?: return@launch
                val tokens =
                    if (local) exampleWords(b, s, t) else gateway.write(cfg.writer, prose(b, s, t))
                tokens.collect { delta ->
                    ensureActive()
                    if (scene.id == s.id) edit(scene.receive(id, delta))
                }
                mutate(id) {
                    it.copy(
                        stage = if (it.text.isBlank()) Stage.Failed else Stage.Ready,
                        error = if (it.text.isBlank()) "没有生成正文" else "",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive)
                    mutate(id) {
                        it.copy(
                            stage =
                                if (it.stage != Stage.Writing) Stage.Blocked
                                else if (it.text.isNotBlank()) Stage.Paused else Stage.Failed,
                            error = friendly(e),
                        )
                    }
            }
        }
    }

    fun adopt() {
        val old = scene
        val changed = old.useTrial()
        if (old === changed) return
        editing = null
        edit(changed)
        message = "已写入正文"
    }

    fun restore(v: Version) {
        if (busy) return
        editing = null
        edit(scene.restore(v))
        message = "已恢复正文"
    }

    fun output(uri: Uri, backup: Boolean) {
        val b = book
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val text = if (backup) store.backup(b) else b.export()
                    val out =
                        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                            ?: error("无法写入文件")
                    out.bufferedWriter().use { it.write(text) }
                }
                message = if (backup) "备份已保存" else "正文已导出"
            } catch (e: Exception) {
                message = friendly(e)
            }
        }
    }

    fun input(uri: Uri, type: String) {
        val b = book
        viewModelScope.launch {
            try {
                val data =
                    withContext(Dispatchers.IO) {
                        val stream =
                            getApplication<Application>().contentResolver.openInputStream(uri)
                                ?: error("无法读取文件")
                        stream.bufferedReader().use { reader ->
                            val chars = CharArray(8192)
                            buildString {
                                    while (true) {
                                        val n = reader.read(chars)
                                        if (n < 0) break
                                        require(length + n <= 16_000_000) { "请把文件拆小再导入" }
                                        appendRange(chars, 0, n)
                                    }
                                }
                                .removePrefix("\uFEFF")
                        }
                    }
                require(data.isNotBlank() && !data.contains('\u0000')) { "请选择 UTF-8 纯文本" }
                when (type) {
                    "backup" -> addBook(store.restore(data))
                    "source" -> store.importSource(b, SourceFile(b.source + " " + b.edition, data))
                    else -> {
                        val pieces =
                            data.textParts(10000).mapIndexed { i, txt ->
                                Scene(title = "导入片段 ${i+1}", passages = listOf(Passage(body = txt)))
                            }
                        addBook(
                            Book(
                                name =
                                    data.lineSequence().first().trim().take(22).ifEmpty { "导入作品" },
                                scenes = pieces,
                            )
                        )
                    }
                }
                message = "导入完成"
            } catch (e: Exception) {
                message = friendly(e)
            }
        }
    }
}

private fun exampleWords(b: Book, s: Scene, t: Trial) = flow {
    val different = t.previous.isNotEmpty()
    val sample =
        when {
            b.fan && different -> "八戒道：“我还欠你一个桃哩。”\n“几时欠的？”\n“今日欠的。你明儿来，老猪还你。”"
            b.fan && s.passages.size > 2 -> "一阵风过，枝头静了下来。八戒低头去拾钵盂，钵底骨碌碌滚着一枚青桃。"
            b.fan -> "八戒眼珠一转，抱起钵盂道：“你既笑我，敢同老猪赌一赌么？”\n“赌便赌。几时赌？”\n“今日天晚了。你明儿还来。”"
            s.text.isNotEmpty() -> "林夏把纸揭下来。她拿出手机，没看纸就按完了十一位数。屏幕暗了。她把它按亮，删掉最后一位，重新按了一遍。"
            different -> "林夏认出了寻人启事上的字。林川的川，末笔总要拐个小钩。她找了七年的哥哥，正在找她。"
            else -> "林夏踮起脚，把哥哥的照片往上挪了挪。一阵风掀开底下那张纸。她伸手去按，正好盖住了照片上的眼睛。\n她慢慢移开手。是她自己的脸。\n失踪日期写的是明天。"
        }
    val rest = if (sample.startsWith(t.text)) sample.drop(t.text.length) else "松针落了下来，谁也没再开口。"
    rest.chunked(3).forEach {
        delay(125)
        emit(it)
    }
}
