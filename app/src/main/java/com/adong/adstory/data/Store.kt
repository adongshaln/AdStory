package com.adong.adstory.data

import android.content.Context
import androidx.room.*
import com.adong.adstory.writing.*
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

internal fun String.textParts(size: Int): List<String> {
    require(size > 1)
    val parts = mutableListOf<String>()
    var i = 0
    while (i < length) {
        var end = minOf(length, i + size)
        if (end < length && this[end - 1].isHighSurrogate()) end--
        parts += substring(i, end)
        i = end
    }
    return parts
}

@Entity(primaryKeys = ["name", "part"])
data class Record(val name: String, val part: Int, val value: String)

@Fts4(notIndexed = ["work", "source", "content"])
@Entity
data class Reference(val work: String, val source: String, val content: String, val tokens: String)

@Dao
interface StoryDao {
    @Query("SELECT value FROM Record WHERE name=:name ORDER BY part")
    suspend fun read(name: String): List<String>

    @Query("DELETE FROM Record WHERE name=:name") suspend fun erase(name: String)

    @Insert suspend fun write(data: List<Record>)

    @Insert suspend fun insertSources(data: List<Reference>)

    @Query("SELECT * FROM Reference WHERE work=:work AND tokens MATCH :q LIMIT 48")
    suspend fun findSources(work: String, q: String): List<Reference>

    @Query("SELECT * FROM Reference WHERE work=:work LIMIT 5")
    suspend fun firstSources(work: String): List<Reference>

    @Query("SELECT * FROM Reference WHERE work=:work")
    suspend fun sources(work: String): List<Reference>
}

@Database(entities = [Record::class, Reference::class], version = 1, exportSchema = true)
abstract class StoryDb : RoomDatabase() {
    abstract fun stories(): StoryDao
}

@Serializable
private data class Index(val current: String, val works: List<Book>, val order: List<List<String>>)

@Serializable
data class Archive(
    val book: Book,
    val version: Int = 1,
    val sources: List<SourceFile> = emptyList(),
)

@Serializable data class SourceFile(val title: String, val content: String)

private val terms = Regex("""[\p{IsHan}]+|[a-zA-Z0-9]+""")

fun tokenize(text: String): List<String> =
    terms
        .findAll(Normalizer.normalize(text, Normalizer.Form.NFKC))
        .flatMap { match ->
            val v = match.value
            if (v[0].code < 128 || v.length == 1) listOf(v.lowercase()) else v.windowed(2)
        }
        .toList()

class Store(private val db: StoryDb) {
    constructor(
        context: Context
    ) : this(Room.databaseBuilder(context, StoryDb::class.java, "stories.db").build())

    private val dao = db.stories()
    private var last: Library? = null

    private suspend fun put(key: String, data: String) {
        dao.erase(key)
        // Keep each cursor row small even with a long scene and its version history.
        dao.write(data.textParts(64000).mapIndexed { i, chunk -> Record(key, i, chunk) })
    }

    private suspend fun get(key: String) = dao.read(key).joinToString("")

    suspend fun load(): Library =
        withContext(Dispatchers.IO) {
            val data = get("index")
            if (data.isBlank()) return@withContext samples()
            val index = codec.decodeFromString<Index>(data)
            Library(
                    index.works.mapIndexed { i, b ->
                        b.copy(
                            scenes =
                                index.order[i].map { id -> codec.decodeFromString<Scene>(get(id)) }
                        )
                    },
                    index.current,
                )
                .recover()
        }

    // Called in order by a single writer. Only changed scenes are serialized.
    suspend fun save(lib: Library) =
        withContext(Dispatchers.IO) {
            val old = last?.books?.flatMap { it.scenes }?.associateBy { it.id }.orEmpty()
            val updates =
                lib.books
                    .flatMap { it.scenes }
                    .filter { old[it.id] !== it }
                    .map { it.id to codec.encodeToString(it) }
            val index =
                Index(
                    lib.currentId,
                    lib.books.map { it.copy(scenes = emptyList()) },
                    lib.books.map { b -> b.scenes.map { it.id } },
                )
            db.withTransaction {
                put("index", codec.encodeToString(index))
                for ((id, text) in updates) put(id, text)
            }
            last = lib
        }

    suspend fun importSource(book: Book, file: SourceFile) =
        withContext(Dispatchers.IO) {
            require(file.content.isNotBlank()) { "原文为空" }
            val refs =
                file.content.textParts(1200).mapIndexed { i, chunk ->
                    Reference(
                        book.id,
                        file.title + " · 片段 " + (i + 1),
                        chunk,
                        tokenize(chunk).joinToString(" "),
                    )
                }
            db.withTransaction { refs.chunked(128).forEach { dao.insertSources(it) } }
        }

    suspend fun lookup(book: Book, query: String): List<Evidence> =
        withContext(Dispatchers.IO) {
            val keys = tokenize(query).filter { it.length >= 2 }.distinct().take(42)
            val matches =
                if (keys.isNotEmpty())
                    dao.findSources(book.id, keys.joinToString(" OR ") { "\"$it\"" })
                else emptyList()
            val refs = matches.ifEmpty { dao.firstSources(book.id) }
            refs
                .sortedByDescending { ref -> keys.count { ref.content.contains(it, true) } }
                .take(4)
                .map {
                    Evidence(it.source, it.content, "作者导入的原文")
                }
        }

    suspend fun backup(book: Book): String =
        withContext(Dispatchers.IO) {
            val files = dao.sources(book.id).map { SourceFile(it.source, it.content) }
            codec.encodeToString(Archive(book, sources = files))
        }

    suspend fun restore(data: String): Book =
        withContext(Dispatchers.IO) {
            val archive = codec.decodeFromString<Archive>(data)
            val src = archive.book
            require(
                archive.version == 1 &&
                    src.scenes.isNotEmpty() &&
                    src.scenes.any { it.id == src.activeId }
            ) {
                "备份格式不支持"
            }
            require(
                src.scenes.all { s ->
                    val target = s.passages.find { it.id == s.pick.passageId }
                    val t = s.trial
                    target != null &&
                        s.passages.map { it.id }.distinct().size == s.passages.size &&
                        s.pick.start() >= 0 &&
                        s.pick.end() <= target.body.length &&
                        s.history.all {
                            it.passages.isNotEmpty() &&
                                it.passages.map { p -> p.id }.distinct().size == it.passages.size
                        } &&
                        (t == null ||
                            (t.pick.start() >= 0 &&
                                t.pick.end() <= t.original.length &&
                                t.rules.size == 3))
                }
            ) {
                "文稿结构不完整"
            }
            val activeIndex = src.scenes.indexOfFirst { it.id == src.activeId }
            val scenes = src.scenes.map { it.copy(id = uid(), trial = it.trial?.paused()) }
            val copy =
                src.copy(
                    id = uid(),
                    name = src.name + "（副本）",
                    scenes = scenes,
                    activeId = scenes[activeIndex].id,
                )
            db.withTransaction { archive.sources.forEach { importSource(copy, it) } }
            copy
        }
}
