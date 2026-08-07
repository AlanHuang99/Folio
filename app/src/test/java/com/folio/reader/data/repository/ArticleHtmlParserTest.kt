package com.folio.reader.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleHtmlParserTest {

    @Test
    fun `splits text and standalone image into separate blocks`() {
        val blocks = ArticleHtmlParser.parse("<p>Intro</p><figure><img src=\"u1\"></figure><p>Body</p>")
        assertEquals(3, blocks.size)
        assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Intro"))
        assertEquals("u1", (blocks[1] as ArticleBlock.Image).url)
        assertTrue((blocks[2] as ArticleBlock.Text).html.contains("Body"))
    }

    @Test
    fun `a bare image becomes an image block`() {
        val blocks = ArticleHtmlParser.parse("<img src=\"only.png\">")
        assertEquals(listOf(ArticleBlock.Image("only.png")), blocks)
    }

    @Test
    fun `consecutive text elements accumulate into one text block`() {
        val blocks = ArticleHtmlParser.parse("<p>A</p><p>B</p>")
        assertEquals(1, blocks.size)
        val text = (blocks[0] as ArticleBlock.Text).html
        assertTrue(text.contains("A") && text.contains("B"))
    }

    @Test
    fun `a bare text node before an image is kept`() {
        val blocks = ArticleHtmlParser.parse("Lead sentence.<figure><img src=\"u\"></figure>")
        assertEquals(2, blocks.size)
        assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Lead sentence"))
        assertEquals("u", (blocks[1] as ArticleBlock.Image).url)
    }

    @Test
    fun `extracts nested images in document order`() {
        val blocks = ArticleHtmlParser.parse(
            "<article><p>Before</p><div><img src=\"https://example.com/hero.jpg\" alt=\"Hero\"></div><p>After</p></article>",
        )

        assertEquals(3, blocks.size)
        assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Before"))
        assertEquals("https://example.com/hero.jpg", (blocks[1] as ArticleBlock.Image).url)
        assertTrue((blocks[2] as ArticleBlock.Text).html.contains("After"))
    }

    @Test
    fun `extracts an image embedded between paragraph text`() {
        val blocks = ArticleHtmlParser.parse(
            "<p>Before <img src=\"https://example.com/a/image.jpg\"> after</p>",
        )

        assertEquals(3, blocks.size)
        assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Before"))
        assertEquals(ArticleBlock.Image("https://example.com/a/image.jpg"), blocks[1])
        assertTrue((blocks[2] as ArticleBlock.Text).html.contains("after"))
    }

    @Test
    fun `prefers a lazy source over a placeholder`() {
        val blocks = ArticleHtmlParser.parse(
            "<img src=\"data:image/gif;base64,placeholder\" data-src=\"https://cdn.example/real.jpg\">",
        )

        assertEquals(ArticleBlock.Image("https://cdn.example/real.jpg"), blocks.single())
    }

    @Test
    fun `uses picture source when img has no usable source`() {
        val blocks = ArticleHtmlParser.parse(
            "<picture><source srcset=\"https://example.com/small.webp 1x, https://example.com/large.webp 2x\"><img alt=\"Cover\"></picture>",
        )

        assertEquals(ArticleBlock.Image("https://example.com/large.webp", "Cover"), blocks.single())
    }

    @Test
    fun `uses picture source instead of an inline placeholder`() {
        val blocks = ArticleHtmlParser.parse(
            "<picture><source srcset=\"https://example.com/photo.webp\"><img src=\"data:image/gif;base64,placeholder\"></picture>",
        )

        assertEquals(ArticleBlock.Image("https://example.com/photo.webp"), blocks.single())
    }

    @Test
    fun `continues ordered list numbering after an image item`() {
        val blocks = ArticleHtmlParser.parse(
            "<ol start=\"4\"><li>Four</li><li><img src=\"photo.jpg\"></li><li>Six</li></ol>",
        )

        assertTrue((blocks[0] as ArticleBlock.Text).html.contains("start=\"4\""))
        assertEquals(ArticleBlock.Image("photo.jpg"), blocks[1])
        assertTrue((blocks[2] as ArticleBlock.Text).html.contains("start=\"6\""))
    }

    @Test
    fun `resolves a relative image against the article url`() {
        val blocks = ArticleHtmlParser.parse(
            "<img src=\"../images/photo.jpg\">",
            "https://example.com/posts/2026/article.html",
        )

        assertEquals(ArticleBlock.Image("https://example.com/posts/images/photo.jpg"), blocks.single())
    }

    @Test
    fun `keeps meaningful image alternative text`() {
        val image = ArticleHtmlParser.parse("<img src=\"hero.jpg\" alt=\" Hero image \">")
            .single() as ArticleBlock.Image

        assertEquals("Hero image", image.description)
    }

    @Test
    fun `blank or null html yields no blocks`() {
        assertEquals(emptyList<ArticleBlock>(), ArticleHtmlParser.parse(""))
        assertEquals(emptyList<ArticleBlock>(), ArticleHtmlParser.parse(null))
    }
}
