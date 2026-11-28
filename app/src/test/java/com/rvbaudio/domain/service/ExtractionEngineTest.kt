package com.rvbaudio.domain.service

import com.rvbaudio.domain.model.ChapterRules
import com.rvbaudio.domain.model.FetchSource
import com.rvbaudio.domain.model.MetadataRules
import com.rvbaudio.domain.model.PageSnapshot
import com.rvbaudio.domain.model.SiteProfileRules
import com.rvbaudio.domain.model.TocRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractionEngineTest {

    private val engine = ExtractionEngine()

    @Test
    fun extractMetadataAndToc_withSiteProfileResolvesRelativeUrls() {
        val html = """
            <html>
              <body>
                <h1 class="novel-title">Kiếm Lai</h1>
                <div class="author"><a href="/author/1">Phong Hỏa</a></div>
                <div class="synopsis">Một câu chuyện kiếm hiệp.</div>
                <div class="cover"><img src="/images/cover.jpg" /></div>
                <div class="chapter-list">
                  <a href="/book/1/chapter-1">Chương 1: Khởi đầu</a>
                  <a href="/book/1/chapter-2">Chương 2: Lên đường</a>
                  <a href="/promo/vip">Quảng cáo</a>
                </div>
                <a class="next-page" href="/book/1?page=2">Trang sau</a>
              </body>
            </html>
        """.trimIndent()

        val snapshot = PageSnapshot(
            finalUrl = "https://example-novel.com/book/1",
            rawHtml = html,
            fetchSource = FetchSource.HTTP,
        )
        val rules = SiteProfileRules(
            domain = "example-novel.com",
            metadataRules = MetadataRules(
                titleSelector = "h1.novel-title",
                authorSelector = ".author a",
                descriptionSelector = ".synopsis",
                coverSelector = ".cover img@src",
            ),
            tocRules = TocRules(
                chapterLinkSelector = ".chapter-list a",
                chapterUrlRegex = "/chapter-\\d+",
                nextPageSelector = "a.next-page",
            ),
        )

        val meta = engine.extractMetadata(snapshot, rules)
        assertEquals("Kiếm Lai", meta.title)
        assertEquals("Phong Hỏa", meta.author)
        assertEquals("Một câu chuyện kiếm hiệp.", meta.description)
        assertEquals("https://example-novel.com/images/cover.jpg", meta.coverUrl)

        val toc = engine.extractToc(snapshot, rules)
        assertEquals(2, toc.items.size)
        assertEquals("https://example-novel.com/book/1/chapter-1", toc.items[0].url)
        assertEquals("https://example-novel.com/book/1?page=2", toc.nextPageUrl)
    }

    @Test
    fun extractChapter_removesAdsAndFallsBackToReadabilityWhenNoRule() {
        val html = """
            <html>
              <body>
                <header><nav><a href="/">Home</a></nav></header>
                <article id="chapter-content">
                  <h2>Chương 1: Đêm khuya</h2>
                  <div class="ads">Quảng cáo rác</div>
                  <p>Đêm khuya, gió lạnh thổi qua hành lang dài của cổ thành khiến ai nấy đều rùng mình.</p>
                  <p>Trần Bình An bước chậm rãi dưới ánh đèn lồng mờ ảo, tay nắm chặt thanh kiếm gỗ đào.</p>
                </article>
              </body>
            </html>
        """.trimIndent()

        val snapshot = PageSnapshot(
            finalUrl = "https://example-novel.com/chapter-1",
            rawHtml = html,
            fetchSource = FetchSource.HTTP,
        )

        val rules = SiteProfileRules(
            domain = "example-novel.com",
            chapterRules = ChapterRules(
                titleSelector = "h2",
                contentSelector = "#chapter-content",
                removeSelectors = listOf(".ads", "h2"),
            ),
        )

        val withRules = engine.extractChapter(snapshot, rules)
        assertFalse(withRules.usedFallback)
        assertEquals("Chương 1: Đêm khuya", withRules.title)
        assertFalse(withRules.content.contains("Quảng cáo rác"))
        assertTrue(withRules.content.contains("Trần Bình An"))

        val fallback = engine.extractChapter(snapshot, rules = null)
        assertTrue(fallback.usedFallback)
        assertTrue(fallback.content.contains("Đêm khuya"))
        assertFalse(fallback.content.contains("Quảng cáo rác"))
    }
}
