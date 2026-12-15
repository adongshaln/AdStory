package com.adong.adstory

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.adong.adstory.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h850dp")
class MotionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun reverseWhileMovingKeepsLastIntent() {
        var open by mutableStateOf(false)
        compose.setContent {
            StoryTheme(night = false, reduce = false) {
                Column {
                    Action("讨论") { open = !open }
                    Reveal(open) { Text("上一段的想法") }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithText("讨论")
        button.performClick()
        compose.mainClock.advanceTimeBy(64)
        button.performClick()
        compose.mainClock.advanceTimeBy(32)
        button.performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("上一段的想法").assertIsDisplayed()
    }

    @Test
    fun reducedMotionKeepsActionsAndDismissal() {
        var page by mutableStateOf<Page?>(null)
        compose.setContent {
            StoryTheme(night = true, reduce = true) {
                Column {
                    Action("打开资料") { page = Page.Materials }
                    Text(if (motion) "动效开启" else "动效关闭")
                }
                Panels(page, { page = null }) { Text("本场依据") }
            }
        }
        compose.onNodeWithText("动效关闭").assertExists()
        compose.onNodeWithText("打开资料").performClick()
        compose.onNodeWithText("本场依据").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("本场依据").assertDoesNotExist()
    }

    @Test
    fun ruleTabsKeepTouchPositionWhenContentHeightChanges() {
        var tab by mutableIntStateOf(0)
        compose.setContent {
            StoryTheme(night = false, reduce = false) {
                Panels(Page.Preset, {}) {
                    Segments(listOf("全书", "本场", "仅本次"), tab) { tab = it }
                    repeat(if (tab == 0) 16 else 1) { Text("附加要求") }
                }
            }
        }
        val button = compose.onNodeWithText("本场")
        val start = button.fetchSemanticsNode().boundsInRoot.center
        button.performClick()
        compose.onAllNodesWithText("附加要求").assertCountEquals(1)
        val end = button.fetchSemanticsNode().boundsInRoot.center
        org.junit.Assert.assertEquals(start, end)
    }

    @Test
    fun dismissingPanelBlocksTapsUntilExitCompletes() {
        var page by mutableStateOf<Page?>(null)
        var opens = 0
        compose.setContent {
            StoryTheme(night = false, reduce = false) {
                Column {
                    Action("资料") {
                        opens++
                        page = Page.Materials
                    }
                }
                Panels(page, { page = null }) { Text("原作依据") }
            }
        }
        val button = compose.onNodeWithText("资料")
        val center = button.fetchSemanticsNode().boundsInRoot.center
        button.performClick()
        compose.onNodeWithText("原作依据").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onRoot().performTouchInput { click(center) }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("原作依据").assertDoesNotExist()
        org.junit.Assert.assertEquals(1, opens)
        compose.onRoot().performTouchInput { click(center) }
        compose.mainClock.advanceTimeBy(800)
        org.junit.Assert.assertEquals(2, opens)
    }
}
