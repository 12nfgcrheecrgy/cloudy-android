package moe.cloudy.android

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import moe.cloudy.android.data.netease.CommentsPage
import moe.cloudy.android.data.netease.Counts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comment and count answers, which NetEase sends in its own shapes. */
class CommentsDecodeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun decodeCommentsPageWithHotAndLatest() {
        val text = """
            {"code":200,"total":2,"more":true,
             "hotComments":[{"commentId":1,"user":{"userId":9,"nickname":"甲","avatarUrl":"http://p1"},"content":"好","time":1700000000000,"likedCount":3,"liked":false}],
             "comments":[{"commentId":2,"user":{"userId":10,"nickname":"乙"},"content":"听","time":1700000001000,"likedCount":0,"liked":true}]}
        """.trimIndent()
        val page = json.decodeFromJsonElement(CommentsPage.serializer(), json.parseToJsonElement(text))
        assertEquals(2, page.total)
        assertTrue(page.more)
        assertEquals(1, page.hot.size)
        assertEquals("好", page.hot[0].content)
        assertEquals(3, page.hot[0].likedCount)
        assertEquals(1, page.comments.size)
        assertTrue(page.comments[0].liked)
    }

    @Test
    fun decodeAlbumCounts() {
        val text = """{"code":200,"subCount":12,"commentCount":34,"shareCount":5}"""
        val counts = json.decodeFromJsonElement(Counts.serializer(), json.parseToJsonElement(text))
        assertEquals(12, counts.saved)
        assertEquals(34, counts.comments)
        assertEquals(5, counts.shares)
        // An answer without counts still parses, all zero.
        val empty = json.decodeFromJsonElement(Counts.serializer(), json.parseToJsonElement("""{"code":200}"""))
        assertEquals(0, empty.saved)
    }
}
