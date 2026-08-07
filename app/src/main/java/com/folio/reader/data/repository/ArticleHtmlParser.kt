package com.folio.reader.data.repository

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import java.net.URI

/** A renderable piece of an article: a run of HTML text, or an image. */
sealed interface ArticleBlock {
    data class Text(val html: String) : ArticleBlock
    data class Image(val url: String, val description: String? = null) : ArticleBlock
}

/**
 * Splits article HTML into ordered text and image blocks. The traversal descends
 * through arbitrary article wrappers and separates images from surrounding text
 * so Coil can load them while the remaining HTML keeps its semantic markup.
 */
object ArticleHtmlParser {
    fun parse(html: String?, baseUrl: String? = null): List<ArticleBlock> {
        if (html.isNullOrBlank()) return emptyList()

        val body = Jsoup.parseBodyFragment(html, baseUrl.orEmpty()).body()
        body.select("script, style, noscript, iframe").remove()
        val blocks = mutableListOf<ArticleBlock>()

        fun addText(fragment: String) {
            val text = fragment.trim()
            if (text.isEmpty()) return
            val previous = blocks.lastOrNull()
            if (previous is ArticleBlock.Text) {
                blocks[blocks.lastIndex] = previous.copy(html = previous.html + "\n" + text)
            } else {
                blocks += ArticleBlock.Text(text)
            }
        }

        fun addImage(image: Element?, picture: Element? = null) {
            imageSource(image, picture)?.let { source ->
                blocks += ArticleBlock.Image(
                    url = resolveUrl(source, image?.baseUri() ?: picture?.baseUri()),
                    description = image?.attr("alt")?.trim()?.takeIf { it.isNotBlank() },
                )
            }
        }

        fun visit(node: Node) {
            if (node !is Element) {
                addText(node.outerHtml())
                return
            }

            when (node.tagName()) {
                "img" -> addImage(node)
                "picture" -> addImage(node.selectFirst("img"), node)
                else -> {
                    if (node.selectFirst("img, picture") == null) {
                        addText(node.outerHtml())
                        return
                    }

                    val run = StringBuilder()
                    val isOrderedList = node.tagName() == "ol"
                    var orderedListPosition = node.attr("start").toIntOrNull() ?: 1
                    var runStart = orderedListPosition
                    fun flushRun() {
                        if (run.isEmpty()) return
                        val wrapper = node.clone().empty()
                        if (isOrderedList) wrapper.attr("start", runStart.toString())
                        wrapper.html(run.toString())
                        addText(wrapper.outerHtml())
                        run.setLength(0)
                    }

                    node.childNodes().forEach { child ->
                        if (run.isEmpty()) runStart = orderedListPosition
                        val containsImage = child is Element &&
                            (child.tagName() == "img" || child.tagName() == "picture" ||
                                child.selectFirst("img, picture") != null)
                        if (containsImage) {
                            flushRun()
                            visit(child)
                        } else {
                            run.append(child.outerHtml())
                        }
                        if (isOrderedList && child is Element && child.tagName() == "li") {
                            orderedListPosition = (child.attr("value").toIntOrNull() ?: orderedListPosition) + 1
                        }
                    }
                    flushRun()
                }
            }
        }

        body.childNodes().forEach(::visit)
        return blocks
    }

    private fun imageSource(image: Element?, picture: Element?): String? {
        val directCandidates = buildList {
            image?.let {
                add(it.attr("data-src"))
                add(it.attr("data-original"))
                add(it.attr("data-lazy-src"))
                add(srcsetCandidate(it.attr("data-srcset")))
                add(it.attr("src"))
                add(srcsetCandidate(it.attr("srcset")))
            }
        }
        val direct = directCandidates.filterNotNull().filter { it.isNotBlank() }
        val pictureCandidate = picture
            ?.select("source")
            ?.asSequence()
            ?.mapNotNull { source ->
                srcsetCandidate(source.attr("data-srcset"))
                    ?: srcsetCandidate(source.attr("srcset"))
                    ?: source.attr("src").takeIf { it.isNotBlank() }
            }
            ?.lastOrNull()

        return direct.firstOrNull { !it.startsWith("data:", ignoreCase = true) }
            ?: pictureCandidate?.takeUnless { it.startsWith("data:", ignoreCase = true) }
            ?: direct.firstOrNull()
            ?: pictureCandidate
    }

    private fun srcsetCandidate(srcset: String): String? = srcset
        .split(',')
        .asSequence()
        .map { it.trim().substringBefore(' ').trim() }
        .filter { it.isNotBlank() }
        .lastOrNull()

    private fun resolveUrl(source: String, baseUrl: String?): String = runCatching {
        val uri = URI(source)
        if (uri.isAbsolute || baseUrl.isNullOrBlank()) source else URI(baseUrl).resolve(uri).toString()
    }.getOrDefault(source)
}
