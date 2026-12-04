package jp.okame.yano.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchParserTest {
    private val rules = TestFiles.rules()

    @Test fun parsesCardsNextAndTotal() {
        val p = SearchParser.parse(TestFiles.fixture("search_page.html"), "https://auctions.yahoo.co.jp/search/search?p=x", rules)
        assertEquals(listOf("x1000001", "b2000002"), p.items.map { it.id })
        val a = p.items[0]
        assertEquals("カメラ A", a.title)
        assertEquals("https://img.example/a.jpg", a.image)
        assertEquals(1200L, a.price)
        assertEquals(3, a.bids)
        assertEquals("2日", a.timeLeft)
        val b = p.items[1]
        assertEquals("https://img.example/b.jpg", b.image)
        assertTrue(b.buyNow)
        assertEquals("5時間", b.timeLeft)
        assertEquals(1234, p.total)
        assertEquals("li.Product", p.selector)
        assertTrue(p.next!!.startsWith("https://auctions.yahoo.co.jp/search/search?") && p.next!!.contains("b=101"))
    }

    @Test fun offsetUrl() {
        val u = SearchParser.withOffset("https://auctions.yahoo.co.jp/search/search?p=a&b=1#top", rules, 101)
        assertEquals("https://auctions.yahoo.co.jp/search/search?p=a&b=101&n=100", u)
        assertEquals(101, SearchParser.offsetOf(u, rules))
        assertEquals(1, SearchParser.offsetOf("https://x/?p=a", rules))
    }

    @Test fun emptyPageReportsCards() {
        val p = SearchParser.parse("<html><head><title>トップ</title></head><body><li class='Product'>no link</li></body></html>", "https://auctions.yahoo.co.jp/", rules)
        assertTrue(p.items.isEmpty())
        assertEquals("トップ", p.pageTitle)
    }

    @Test fun newDesignWithoutProductClassUsesLinks() {
        val p = SearchParser.parse(TestFiles.fixture("search_page_2025.html"), "https://auctions.yahoo.co.jp/search/search?p=x&n=100", rules)
        assertEquals(listOf("n1000001", "m2000002"), p.items.map { it.id })
        assertEquals("リンクから推定", p.selector)
        val a = p.items[0]
        assertEquals("即決 COLE HAAN コールハーン 26.5cm", a.title)
        assertEquals("https://img.example/n1.jpg", a.image)
        assertEquals(12600L, a.price)
        assertTrue(a.buyNow)
        assertEquals("18時間", a.timeLeft)
        assertEquals(329, p.total)
        assertTrue(p.next!!, p.next!!.contains("b=101"))
    }

    @Test fun diagnosisWhenNothingFound() {
        val p = SearchParser.parse("<html><body><div class='x'><a href='/top'>トップ</a></div></body></html>", "https://auctions.yahoo.co.jp/", rules)
        assertTrue(p.diagnosis!!, p.diagnosis!!.startsWith("商品リンク0個"))
    }
}
