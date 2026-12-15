package com.adong.adstory

import androidx.room.Room
import com.adong.adstory.data.*
import com.adong.adstory.writing.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class StoreTest {
    @Test
    fun localSearchBackupAndSceneIsolation() = runBlocking {
        val db =
            Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), StoryDb::class.java)
                .build()
        try {
            val store = Store(db)
            val lib = samples()
            store.save(lib)
            assertEquals(lib, store.load())
            val longText = "字".repeat(64000) + "🌳" + "后文".repeat(35000)
            assertEquals(longText, longText.textParts(64001).joinToString(""))
            val longScene = Scene(passages = listOf(Passage(body = longText)))
            val novel = Book(name = "长篇", scenes = listOf(longScene))
            store.save(Library(listOf(novel)))
            assertEquals(longText, store.load().current.active.text)
            val b = lib.current
            store.importSource(b, SourceFile("原文", "众人经过白虎岭。八戒提着空钵。"))
            assertTrue(store.lookup(b, "白虎岭").first().excerpt.contains("白虎岭"))
            assertTrue(store.lookup(lib.books.last(), "八戒").isEmpty())
            val backup = store.backup(b)
            val clone = store.restore(backup)
            assertNotEquals(b.id, clone.id)
            assertEquals(b.export(), clone.export())
            assertEquals(1, store.lookup(clone, "八戒").size)
        } finally {
            db.close()
        }
    }
}
