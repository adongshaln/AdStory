package com.adong.adstory.writing

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val codec = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun uid() = UUID.randomUUID().toString()

fun words(value: String) =
    value
        .codePoints()
        .filter { !Character.isWhitespace(it) && !Character.isSpaceChar(it) }
        .count()
        .toInt()

@Serializable
data class Rules(
    val length: String = "继承",
    val min: Int = 800,
    val max: Int = 1200,
    val rewrite: Boolean = false,
    val style: String = "继承",
    val custom: String = "",
    val extra: String = "",
    val enabled: Boolean = true,
    val position: String = "指令之后",
    val revision: String = uid(),
) {
    fun error(): String? =
        when {
            length == "指定范围" && (min !in 1..99999 || max !in min..99999) -> "请检查字数范围，最少字数不能超过最多字数"
            style == "自定义" && custom.isBlank() -> "请填写文风描述"
            else -> null
        }
}

@Serializable data class Turn(val me: String, val ai: String)

@Serializable
data class Passage(
    val id: String = uid(),
    val body: String = "",
    val turns: List<Turn> = emptyList(),
    val open: Boolean = true,
)

@Serializable
data class Version(
    val reason: String,
    val passages: List<Passage>,
    val time: Long = System.currentTimeMillis(),
    val references: List<Evidence> = emptyList(),
)

@Serializable
data class Pick(val passageId: String, val from: Int, val to: Int) {
    val replacing
        get() = from != to

    fun start() = minOf(from, to)

    fun end() = maxOf(from, to)
}

@Serializable
data class Evidence(
    val title: String,
    val excerpt: String,
    val origin: String = "",
    val style: String = "",
    val facts: String = "",
)

@Serializable
enum class Stage {
    Searching,
    Checking,
    Writing,
    Paused,
    Ready,
    Blocked,
    Failed,
}

@Serializable
data class Trial(
    val run: String = uid(),
    val pick: Pick,
    val original: String,
    val prompt: String,
    val rules: List<Rules>,
    val stage: Stage,
    val text: String = "",
    val previous: List<String> = emptyList(),
    val error: String = "",
    val parked: Boolean = false,
    val started: Boolean = false,
    val references: List<Evidence> = emptyList(),
    val basis: String = "",
) {
    val running
        get() = stage in setOf(Stage.Searching, Stage.Checking, Stage.Writing)

    fun paused() = if (!running) this else copy(stage = Stage.Paused, error = "")
}

@Serializable
data class Scene(
    val id: String = uid(),
    val title: String = "第一章",
    val passages: List<Passage> = listOf(Passage()),
    val pick: Pick = passages.last().let { Pick(it.id, it.body.length, it.body.length) },
    val chat: Boolean = false,
    val ask: String = "",
    val direction: String = "",
    val rules: Rules = Rules(position = "原文附近"),
    val once: Rules = Rules(),
    val history: List<Version> = emptyList(),
    val trial: Trial? = null,
    val notes: String = "",
    val evidence: List<Evidence> = emptyList(),
) {
    val text
        get() = passages.map { it.body }.filter { it.isNotBlank() }.joinToString("\n\n")

    val active
        get() = passages.firstOrNull { it.id == pick.passageId } ?: passages.last()

    fun changePassage(pid: String, block: (Passage) -> Passage) =
        copy(passages = passages.map { if (it.id == pid) block(it) else it })

    fun snapshot(label: String) =
        copy(history = (listOf(Version(label, passages, references = evidence)) + history).take(24))

    fun restore(version: Version): Scene {
        val p = version.passages.last()
        return snapshot("恢复前")
            .copy(
                passages = version.passages,
                evidence = version.references,
                pick = Pick(p.id, p.body.length, p.body.length),
            )
    }

    fun conflict(t: Trial) = passages.none { it.id == t.pick.passageId && it.body == t.original }

    // Restoring an older manuscript can remove the draft's original paragraph.
    // Keep displaying the draft at the end without changing its write target.
    fun trialIndex(t: Trial) =
        passages
            .indexOfFirst { it.id == t.pick.passageId }
            .let {
                if (it >= 0) it else passages.lastIndex
            }

    fun useTrial(): Scene {
        val t = trial ?: return this
        if (t.stage != Stage.Ready || t.text.isBlank() || conflict(t)) return this
        val p = passages.first { it.id == t.pick.passageId }
        val a = t.pick.start()
        val b = t.pick.end()
        val fresh = t.text.trim()
        val list = passages.toMutableList()
        val pos = list.indexOf(p)
        val target: Pick
        if (a == b && b == p.body.length && (p.turns.isNotEmpty() || b > 0)) {
            val new = Passage(body = fresh)
            list.add(pos + 1, new)
            target = Pick(new.id, fresh.length, fresh.length)
        } else {
            list[pos] = p.copy(body = p.body.replaceRange(a, b, fresh))
            target = Pick(p.id, a + fresh.length, a + fresh.length)
        }
        return snapshot(if (a == b) "插入前" else "改写前")
            .copy(
                passages = list,
                pick = target,
                evidence = t.references,
                trial = null,
                direction = "",
                chat = false,
            )
    }

    fun receive(run: String, delta: String): Scene {
        val t = trial ?: return this
        if (t.run != run || t.stage != Stage.Writing || (!t.started && delta.isBlank())) return this
        val changed =
            if (t.started) this else changePassage(t.pick.passageId) { it.copy(open = false) }
        return changed.copy(
            trial = t.copy(started = true, text = t.text + delta),
            once = if (!t.started && t.rules.last().revision == once.revision) Rules() else once,
        )
    }
}

@Serializable
data class Book(
    val id: String = uid(),
    val name: String,
    val source: String = "",
    val edition: String = "",
    val searchTerms: String = "",
    val example: Boolean = false,
    val people: String = "",
    val rules: Rules =
        Rules(
            length = "指定范围",
            style = if (source.isBlank()) "克制白描" else "跟随原著",
            position = "上下文之前",
        ),
    val scenes: List<Scene> = listOf(Scene()),
    val activeId: String = scenes.first().id,
) {
    val fan
        get() = source.isNotBlank()

    val active
        get() = scenes.first { it.id == activeId }

    fun update(s: Scene) = copy(scenes = scenes.map { if (it.id == s.id) s else it })

    fun rulesFor(s: Scene) = listOf(rules, s.rules, s.once)

    fun export() = scenes.joinToString("\n\n") { it.title + "\n\n" + it.text }

    fun priorText(s: Scene): String {
        val index = scenes.indexOfFirst { it.id == s.id }
        return scenes.take(index.coerceAtLeast(0)).takeLast(2).joinToString("\n") {
            it.text.takeLast(2500)
        }
    }
}

@Serializable
data class Library(val books: List<Book>, val currentId: String = books.first().id) {
    val current
        get() = books.first { it.id == currentId }

    fun replace(book: Book) = copy(books = books.map { if (it.id == book.id) book else it })

    fun recover() =
        copy(
            books =
                books.map { b ->
                    b.copy(scenes = b.scenes.map { it.copy(trial = it.trial?.paused()) })
                }
        )
}

val classic =
    Evidence(
        "《西游记》第二十八回 · 松林化斋",
        "你看他出了松林，往西行经十馀里，更不曾撞著一个人家，真是有狼虎无人烟的去处。",
        "https://zh.wikisource.org/zh-hans/西遊記/第028回",
        "用说书人的口吻推进。叙述者称八戒为“呆子”，八戒自称“老猪”，让空钵与大话形成反差。",
        "悟空被逐后回花果山。唐僧一行过白虎岭，八戒化斋未遇人家。",
    )

fun samples(): Library {
    val first =
        Passage(
            body = "八戒走了十来里路，没寻着半户人家。他把个空钵盂往松根下一顿。",
            turns =
                listOf(
                    Turn("悟空回来了，先别让他露面。", "让八戒冲着空钵发牢骚，树上有人忍不住接一句。"),
                    Turn("师父还不能知道。", "把这场对话放在松林深处，留他们师兄弟单独说话。"),
                ),
            open = false,
        )
    val next =
        Passage(
            body = "“此间人家好悭吝！便是我那师兄来，也化不得一粒米。”\n忽听树上有人笑道：“你可曾见半个人家？却怪谁悭吝？”",
            turns = listOf(Turn("八戒想留住师兄，又不肯开口求他。", "让八戒先邀他打赌。悟空一问“几时赌”，八戒就能顺势说“明儿还来”。")),
        )
    return Library(
        listOf(
            Book(
                id = "example-fan",
                name = "白虎岭之后",
                source = "西游记",
                edition = "百回本",
                searchTerms = "白虎岭 八戒 松林 化斋",
                example = true,
                people = "本作改编：悟空当晚悄悄折返。八戒嘴硬，心里挂念师兄。唐僧尚不知情。",
                scenes =
                    listOf(
                        Scene(
                            title = "第一章　空钵",
                            passages = listOf(first, next),
                            chat = true,
                            direction = "借一场赌约留住悟空，别开口求他。",
                            rules = Rules(extra = "师父不能察觉。", position = "原文附近"),
                            once =
                                Rules(length = "指定范围", min = 50, max = 80, extra = "写到八戒约好明日再见就停。"),
                        )
                    ),
            ),
            Book(
                id = "example-original",
                name = "台风眼",
                example = true,
                people = "林夏找了哥哥林川七年。",
                scenes =
                    listOf(
                        Scene(
                            title = "第一章　候车室",
                            direction = "台风夜，老车站。她找了哥哥七年。再加一张日期写着明天的寻人启事。",
                            once = Rules(length = "指定范围", min = 60, max = 120),
                        )
                    ),
            ),
        )
    )
}
