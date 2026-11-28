package com.rvbaudio.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomSimplifierTest {

    private val simplifier = DomSimplifier()

    @Test
    fun simplify_removesScriptsStylesCommentsAndNoisyAttributesWhileKeepingStructure() {
        val rawHtml = """
            <html>
              <head>
                <style>.ads { color: red; }</style>
                <script>alert('tracking');</script>
              </head>
              <body>
                <!-- secret comment -->
                <div id="chapter-content" class="content" style="font-size:14px" onclick="track()" data-track="123">
                  <svg><path d="M0 0"/></svg>
                  <p>Đoạn văn chính của chương truyện.</p>
                  <a href="/chap-2" title="Next">Chương sau</a>
                </div>
              </body>
            </html>
        """.trimIndent()

        val simplified = simplifier.simplify(rawHtml, "https://example.com")

        assertFalse(simplified.contains("<script"))
        assertFalse(simplified.contains("<style"))
        assertFalse(simplified.contains("<svg"))
        assertFalse(simplified.contains("secret comment"))
        assertFalse(simplified.contains("onclick"))
        assertFalse(simplified.contains("data-track"))
        assertTrue(simplified.contains("id=\"chapter-content\""))
        assertTrue(simplified.contains("href=\"/chap-2\""))
        assertTrue(simplified.contains("Đoạn văn chính của chương truyện."))
    }
}
