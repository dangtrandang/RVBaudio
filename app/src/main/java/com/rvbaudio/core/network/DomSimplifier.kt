package com.rvbaudio.core.network

import org.jsoup.Jsoup
import org.jsoup.nodes.Comment
import org.jsoup.nodes.Document
import org.jsoup.nodes.Node
import org.jsoup.select.NodeVisitor

/**
 * Strips scripts, styles, SVGs, iframes, comments, and noisy attributes from raw HTML
 * while preserving structural tags and key attributes (id, class, href, src, title, alt).
 */
class DomSimplifier {

    fun simplify(rawHtml: String, baseUri: String = ""): String {
        if (rawHtml.isBlank()) return ""
        val doc: Document = Jsoup.parse(rawHtml, baseUri)
        doc.select(NOISE_TAGS).remove()

        // Remove HTML comments
        val comments = mutableListOf<Node>()
        doc.traverse(
            object : NodeVisitor {
                override fun head(node: Node, depth: Int) {
                    if (node is Comment) comments.add(node)
                }

                override fun tail(node: Node, depth: Int) = Unit
            },
        )
        comments.forEach { it.remove() }

        // Keep only structurally useful attributes
        for (element in doc.allElements) {
            val attrsToRemove = element.attributes()
                .map { it.key }
                .filter { key -> key.lowercase() !in ALLOWED_ATTRIBUTES }
            attrsToRemove.forEach { element.removeAttr(it) }
        }

        doc.outputSettings().prettyPrint(false)
        return doc.html()
    }

    private companion object {
        const val NOISE_TAGS = "script, style, svg, noscript, iframe, canvas, template, link[rel=stylesheet]"
        val ALLOWED_ATTRIBUTES = setOf("id", "class", "href", "src", "title", "alt", "rel", "content", "name", "property")
    }
}
