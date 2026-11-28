package dev.julminus.mediagrab

import org.junit.Assert.assertEquals
import org.junit.Test

class NetscapeCookiesTest {
    @Test
    fun convertsWebViewHeader() {
        val header = "csrftoken=abc; sessionid=123%3AXyZ%3A2; rur=\"CLN\\05412\"; junk; ig_did=A=B="
        assertEquals(
            "# Netscape HTTP Cookie File\n" +
                ".instagram.com\tTRUE\t/\tTRUE\t99\tcsrftoken\tabc\n" +
                ".instagram.com\tTRUE\t/\tTRUE\t99\tsessionid\t123%3AXyZ%3A2\n" +
                ".instagram.com\tTRUE\t/\tTRUE\t99\trur\t\"CLN\\05412\"\n" +
                ".instagram.com\tTRUE\t/\tTRUE\t99\tig_did\tA=B=\n",
            toNetscapeCookies(header, 99),
        )
    }
}
