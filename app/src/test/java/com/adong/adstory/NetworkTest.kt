package com.adong.adstory

import com.adong.adstory.data.Server
import com.adong.adstory.providers.Gateway
import com.adong.adstory.providers.extractLinks
import com.adong.adstory.writing.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class NetworkTest {
    @Test
    fun streamingIgnoresNonProseFields() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "text/event-stream")
                    .setBody(
                        """data: {"choices":[{"delta":{"role":"assistant","reasoning_content":"其他信息"}}]}

data: {"choices":[{"delta":{"content":"明天"}}]}

data: {"choices":[{"delta":{"content":"见。"},"finish_reason":"stop"}]}

data: [DONE]

"""
                    )
            )
            val endpoint = Server(server.url("v1").toString(), "demo", "test-token")
            assertEquals(listOf("明天", "见。"), Gateway().write(endpoint, Prompt("写作", "继续")).toList())
            val sent = server.takeRequest()
            assertEquals("/v1/chat/completions", sent.path)
            assertEquals("Bearer test-token", sent.getHeader("Authorization"))
            assertTrue(sent.body.readUtf8().contains("继续"))
        }
    }

    @Test
    fun truncatedResponseIsNotComplete() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setBody("data: {\"choices\":[{\"delta\":{\"content\":\"已收到\"}}]}\n\n")
            )
            val parts = mutableListOf<String>()
            val err = runCatching {
                Gateway()
                    .write(Server(server.url("v1").toString(), "abc"), Prompt("", ""))
                    .toList(parts)
            }
                .exceptionOrNull()
            assertNotNull(err)
            assertEquals(listOf("已收到"), parts)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun extractsOnlyReturnedSources() {
        val root =
            codec.parseToJsonElement(
                """{"output":[{"content":[{"annotations":[{"type":"url_citation","url":"https://example.com/a"}]}]},{"action":{"sources":[{"url":"https://example.com/a"},{"url":"https://example.com/b"}]}}]}"""
            )
        assertEquals(listOf("https://example.com/a", "https://example.com/b"), extractLinks(root))
    }

    @Test
    fun verifiedStyleAndEffectiveLengthReachTheWriter() = runBlocking {
        MockWebServer().use { server ->
            val summary = """{"usable":true,"indices":[1],"facts":"八戒独自化斋","style":"叙述者称八戒为呆子"}"""
            server.enqueue(
                MockResponse()
                    .setBody(
                        """{"choices":[{"message":{"content":${kotlinx.serialization.json.JsonPrimitive(summary)}}}]}"""
                    )
            )
            server.enqueue(
                MockResponse()
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"choices":[{"message":{"content":"八戒笑道。"}}]}""")
            )
            val endpoint = Server(server.url("v1").toString(), "demo")
            val gateway = Gateway()
            val book = samples().current
            val scene = book.active
            val evidence =
                gateway.verify(endpoint, book, listOf(classic.copy(style = "", facts = "")))
            val draft =
                Trial(
                    pick = scene.pick,
                    original = scene.active.body,
                    prompt = scene.direction,
                    rules = book.rulesFor(scene),
                    stage = Stage.Writing,
                    references = evidence,
                )
            val prompt = prose(book, scene, draft)
            assertEquals(listOf("八戒笑道。"), gateway.write(endpoint, prompt).toList())
            assertFalse(server.takeRequest().body.readUtf8().contains("50–80"))
            val sent = server.takeRequest().body.readUtf8()
            assertTrue(sent.contains("叙述者称八戒为呆子"))
            assertTrue(sent.contains("八戒独自化斋"))
            assertTrue(sent.contains("50–80 字"))
            assertFalse(sent.contains("800–1200 字"))
            assertTrue(sent.indexOf("师父不能察觉") < sent.indexOf(scene.direction))
            assertTrue(sent.indexOf(scene.direction) < sent.indexOf("50–80 字"))
        }
    }

    @Test
    fun summaryAloneCannotPassTheWritingGate() = runBlocking {
        MockWebServer().use { server ->
            val msg = """{"usable":false,"indices":[],"missing":"只有梗概"}"""
            server.enqueue(
                MockResponse()
                    .setBody(
                        """{"choices":[{"message":{"content":${kotlinx.serialization.json.JsonPrimitive(msg)}}}]}"""
                    )
            )
            val endpoint = Server(server.url("v1").toString(), "demo")
            val gateway = Gateway()
            val book = samples().current
            val result = runCatching { gateway.verify(endpoint, book, listOf(classic)) }
            assertEquals("只有梗概", result.exceptionOrNull()?.message)
            assertEquals(1, server.requestCount)
            val request = server.takeRequest().body.readUtf8()
            assertFalse(request.contains(book.active.direction))
            assertFalse(request.contains(book.people))
        }
    }
}
