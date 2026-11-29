package moe.cloudy.android

import moe.cloudy.android.data.netease.parseSessionCookie
import moe.cloudy.android.data.netease.secureUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Session cookies pasted for login parse into domain-qualified cookies, and urls are https. */
class SessionCookieTest {

    @Test
    fun parsesACookieHeaderKeepingOnlyTheSession() {
        val cookies = parseSessionCookie("Cookie: MUSIC_U=abc==; __csrf=def; NMTID=xyz; OTHER=1")!!
        assertEquals(2, cookies.size)
        assertEquals("MUSIC_U", cookies[0].name)
        assertEquals("abc==", cookies[0].value)
        // OkHttp refuses a cookie without a domain, so they carry the site's.
        assertEquals("music.163.com", cookies[0].domain)
        assertEquals("__csrf", cookies[1].name)
    }

    @Test
    fun aBareMusicUValueIsAccepted() {
        val cookies = parseSessionCookie("  MUSIC_U_VALUE_123  ")!!
        assertEquals(1, cookies.size)
        assertEquals("MUSIC_U", cookies[0].name)
        assertEquals("MUSIC_U_VALUE_123", cookies[0].value)
    }

    @Test
    fun textWithoutSessionIsRejected() {
        assertNull(parseSessionCookie(""))
        assertNull(parseSessionCookie("OTHER=1; ANOTHER=2"))
        assertNull(parseSessionCookie("two words"))
    }

    @Test
    fun urlsGoOverHttps() {
        assertEquals("https://p1.music.126.net/a.jpg", secureUrl("http://p1.music.126.net/a.jpg"))
        assertEquals("https://p1.music.126.net/a.jpg", secureUrl("https://p1.music.126.net/a.jpg"))
        assertEquals("", secureUrl(""))
        assertTrue(secureUrl("HTTP://x") == "HTTP://x") // only the lower-case scheme is rewritten
    }
}
