package com.adong.adstory

import com.adong.adstory.writing.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class WritingTest {
    private val b = samples().current
    private val s = b.active
    private val run =
        Trial(
            pick = s.pick,
            original = s.active.body,
            prompt = "留住悟空",
            rules = b.rulesFor(s),
            stage = Stage.Writing,
            references = listOf(classic),
        )

    @Test
    fun narrowRuleOverridesOnlySameField() {
        val p = plan(b.rulesFor(s), false, listOf(classic))
        assertEquals(50..80, p.range)
        assertEquals("跟随原著", p.style)
        assertTrue(p.preview().contains("师父不能察觉"))
        assertTrue(p.preview().contains("老猪"))
        assertFalse(p.preview().contains("800"))
        assertEquals(null, plan(b.rulesFor(s), true).range)
        assertEquals(
            50..80,
            plan(b.rulesFor(s).dropLast(1) + s.once.copy(rewrite = true), true).range,
        )
        assertEquals(null, plan(b.rulesFor(s).dropLast(1) + Rules(length = "不限字数"), false).range)
        assertNotNull(Rules(length = "指定范围", min = 20, max = 10).error())
    }

    @Test
    fun nothingConsumedBeforeRealText() {
        assertEquals(s, s.receive(run.run, ""))
        val pending = s.copy(trial = run)
        assertEquals(pending, pending.receive(run.run, "  \n"))
        assertEquals(pending, pending.receive("wrong", "不应该出现"))
        val started = pending.receive(run.run, "我")
        assertEquals(800..1200, plan(b.rulesFor(started), false).range)
        assertEquals(50..80, plan(started.trial!!.rules, false).range)
        assertFalse(started.active.open)
        assertEquals(s.text, started.text)
        val reopened = started.changePassage(s.pick.passageId) { it.copy(open = true) }
        val later = reopened.receive(run.run, "来了")
        assertTrue(later.active.open)
        assertEquals("我来了", later.trial?.text)
        val paused = later.copy(trial = later.trial!!.paused())
        assertEquals(paused, paused.receive(run.run, "迟到的文字"))
    }

    @Test
    fun resumedRunCountsOnlyRemaining() {
        assertEquals(4, words("你 🌳 好\n。"))
        val p = plan(run.rules, false, listOf(classic), "一二三四五")
        assertTrue(p.preview().contains("45–75"))
        val updated = s.copy(trial = run, once = Rules(length = "指定范围", min = 20, max = 30))
        assertEquals(updated.once, updated.receive(run.run, "新").once)
    }

    @Test
    fun staleTextCannotBeOverwritten() {
        val pending = s.copy(trial = run.copy(stage = Stage.Ready, text = "续写"))
        val typed = pending.changePassage(s.active.id) { it.copy(body = it.body + "手写") }
        assertEquals(typed, typed.useTrial())
        val added = pending.useTrial()
        assertEquals(s.text + "\n\n续写", added.text)
        assertEquals(listOf(classic), added.evidence)
        assertTrue(added.restore(added.history.first()).evidence.isEmpty())
        assertEquals(s.passages, added.restore(added.history.first()).passages)
        assertFalse(added.text.contains("让八戒先邀"))
        assertFalse(b.update(added).export().contains("作者"))
    }

    @Test
    fun replaceOnlyTarget() {
        val t = run.copy(pick = Pick(s.active.id, 4, 0), stage = Stage.Ready, text = "改过")
        val out = s.copy(trial = t).useTrial()
        assertEquals("改过" + s.active.body.substring(4), out.active.body)
        assertEquals(s.passages.first(), out.passages.first())
        assertEquals(2, out.pick.start())
    }

    @Test
    fun restoringBeforeTargetExistedKeepsDraftUntilAuthorRetargets() {
        val t = run.copy(stage = Stage.Ready, text = "明日再来。", parked = true)
        val before = Version("第一段", listOf(s.passages.first()))
        val old = s.copy(trial = t).restore(before)
        assertEquals(t, old.trial)
        assertEquals(old.passages.lastIndex, old.trialIndex(t))
        assertTrue(old.conflict(t))
        assertSame(old, old.useTrial())
        val attached = t.copy(pick = old.pick, original = old.active.body, parked = false)
        assertEquals(old.text + "\n\n明日再来。", old.copy(trial = attached).useTrial().text)
    }

    @Test
    fun promptHasOnlyApplicableText() {
        val other = Scene(title = "以后", passages = listOf(Passage(body = "后来兄弟回了花果山")))
        val work = b.copy(scenes = b.scenes + other)
        val request = prose(work, s, run)
        assertTrue(request.user.contains("留住悟空"))
        assertFalse(request.user.contains("后来兄弟"))
        assertFalse(request.user.contains("让八戒先邀"))
        assertTrue(request.user.contains("50–80"))
        assertFalse(discussion(work, s, "试试看").user.contains("50–80"))
    }

    @Test
    fun processDeathKeepsDraftButNeverRestartsNetwork() {
        val lib = Library(listOf(b.update(s.copy(trial = run.copy(text = "部分试稿")))))
        val saved = codec.encodeToString(lib)
        val restored = codec.decodeFromString<Library>(saved).recover()
        assertEquals(Stage.Paused, restored.current.active.trial?.stage)
        assertEquals("部分试稿", restored.current.active.trial?.text)
        assertEquals(s.text, restored.current.active.text)
    }
}
