package com.example.teethree.ui

import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Paragraph
import org.commonmark.parser.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownFindTest {
    @Test
    fun findSpansInlineFormattingAndCountsOccurrencesAcrossNativeBlocks() {
        val document =
            Parser.builder().build().parse("A **needle** and `needle`.\n\n```text\nneedle\n```")
        val first = findMarkdownTarget(document, MarkdownFind("needle", 0))!!
        val second = findMarkdownTarget(document, MarkdownFind("needle", 1))!!
        val code = findMarkdownTarget(document, MarkdownFind("needle", 2))!!
        assertTrue(first.node is Paragraph)
        assertEquals(2, first.start)
        assertEquals(13, second.start)
        assertEquals(first.node, second.node)
        assertTrue(code.node is FencedCodeBlock)
        assertEquals(0, code.start)
        assertNull(findMarkdownTarget(document, MarkdownFind("needle", 3)))
    }

    @Test
    fun hiddenLinkDestinationsDoNotStealTheVisibleOccurrenceAndSoftBreaksKeepOffsets() {
        val parser = Parser.builder().build()
        val links = parser.parse("[visible](https://needle.invalid) **nee**dle")
        assertEquals(8, findMarkdownTarget(links, MarkdownFind("needle", 0))!!.start)
        assertNull(findMarkdownTarget(links, MarkdownFind("invalid", 0)))
        val line = findMarkdownTarget(parser.parse("first\nline"), MarkdownFind("first line", 0))!!
        assertEquals(0, line.start)
        assertEquals(10, line.end)
    }

    @Test
    fun picturesPartTheirParagraphAndTheirWordsAreNotThereToFind() {
        val parser = Parser.builder().build()
        val document =
            parser.parse("Scan this:\n![pair code](/tmp/pair%20qr.png)\nthen the needle ![x](t3-context://v1/image/a)")
        val paragraph = document.firstChild
        val parts = paragraphParts(paragraph, pictures = true)
        assertEquals(3, parts.size)
        assertEquals("Scan this:", inlineWords(parts[0]))
        val picture = parts[1] as ParagraphPart.Picture
        assertEquals("pair code", picture.alt)
        assertEquals(com.example.teethree.data.MessageImageSource.HostFile("/tmp/pair qr.png"), picture.source)
        // A context reference is not a picture: it stays words, as it was.
        assertEquals("then the needle [Image: x]", inlineWords(parts[2]))
        // Offsets count the words alone, across the picture.
        val hit = findMarkdownTarget(document, MarkdownFind("needle", 0), pictures = true)!!
        assertEquals("Scan this:".length + "then the ".length, hit.start)
        assertNull(findMarkdownTarget(document, MarkdownFind("pair code", 0), pictures = true))
        // Without a loader nothing changes: the picture is its words.
        assertEquals(1, paragraphParts(paragraph, pictures = false).size)
        val plain = findMarkdownTarget(document, MarkdownFind("pair code", 0))!!
        assertEquals("Scan this: [Image: ".length, plain.start)
    }

    private fun inlineWords(part: ParagraphPart) =
        (part as ParagraphPart.Words).nodes.joinToString("") {
            when (it) {
                is org.commonmark.node.Text -> it.literal
                is org.commonmark.node.SoftLineBreak -> "\n"
                is org.commonmark.node.Image ->
                    "[Image: " + (it.firstChild as org.commonmark.node.Text).literal + "]"
                else -> ""
            }
        }
}
