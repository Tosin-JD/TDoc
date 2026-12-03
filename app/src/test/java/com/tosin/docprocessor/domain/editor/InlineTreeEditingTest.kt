package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T10: inline text edits must not flatten container boundaries.
 *
 * A caret or deletion that starts inside a revision, content control, hyperlink
 * or field must leave that wrapper in place; only a deletion that covers a
 * container completely removes it.
 */
class InlineTreeEditingTest {

    private fun text(value: String, style: TextStyle = TextStyle()) = InlineNode.Text(value, style)

    private fun revision(vararg children: InlineNode) =
        InlineNode.Revision(RevisionKind.INSERTION, author = "Ada", children = children.toList())

    private fun contentControl(vararg children: InlineNode) =
        InlineNode.ContentControl(tag = "customer", children = children.toList())

    private fun hyperlink(vararg children: InlineNode) =
        InlineNode.Hyperlink(children = children.toList(), target = "https://example.com")

    private fun flatten(nodes: List<InlineNode>): String = InlineTreeEditing.length(nodes).let {
        buildString {
            fun walk(list: List<InlineNode>) {
                list.forEach { node ->
                    when (node) {
                        is InlineNode.Text -> append(node.text)
                        is InlineNode.Span -> walk(node.children)
                        is InlineNode.Hyperlink -> walk(node.children)
                        is InlineNode.Revision -> walk(node.children)
                        is InlineNode.ContentControl -> walk(node.children)
                        is InlineNode.Field -> walk(node.result)
                        is InlineNode.Ruby -> walk(node.base)
                        else -> Unit
                    }
                }
            }
            walk(nodes)
        }
    }

    @Test
    fun `insert inside a revision keeps the revision wrapper`() {
        val nodes = listOf(text("before"), revision(text("draft")), text("after"))

        val updated = InlineTreeEditing.insertText(nodes, offset = 8, text = "X")

        assertEquals("beforedrXaftafter", flatten(updated))
        val wrapper = updated.filterIsInstance<InlineNode.Revision>().single()
        assertEquals(RevisionKind.INSERTION, wrapper.kind)
        assertEquals("Ada", wrapper.author)
        assertEquals("drXaft", flatten(wrapper.children))
    }

    @Test
    fun `insert at the end of a revision does not extend the revision`() {
        val nodes = listOf(revision(text("draft")), text("after"))

        val updated = InlineTreeEditing.insertText(nodes, offset = 5, text = "X")

        val wrapper = updated.filterIsInstance<InlineNode.Revision>().single()
        assertEquals("draft", flatten(wrapper.children))
        assertEquals("draftXafter", flatten(updated))
        assertTrue(updated.drop(1).first() is InlineNode.Text)
    }

    @Test
    fun `partial deletion keeps a content control boundary`() {
        val nodes = listOf(text("a"), contentControl(text("hello")), text("z"))

        val updated = InlineTreeEditing.deleteRange(nodes, start = 3, end = 5)

        assertEquals("aheoz", flatten(updated))
        val wrapper = updated.filterIsInstance<InlineNode.ContentControl>().single()
        assertEquals("customer", wrapper.tag)
        assertEquals("heo", flatten(wrapper.children))
    }

    @Test
    fun `deletion covering a whole container removes it`() {
        val nodes = listOf(text("a"), contentControl(text("hello")), text("z"))

        val updated = InlineTreeEditing.deleteRange(nodes, start = 1, end = 6)

        assertEquals("az", flatten(updated))
        assertTrue(updated.none { it is InlineNode.ContentControl })
    }

    @Test
    fun `partial deletion keeps a hyperlink boundary and its target`() {
        val nodes = listOf(hyperlink(text("example")))

        val updated = InlineTreeEditing.deleteRange(nodes, start = 2, end = 4)

        assertEquals("exple", flatten(updated))
        val link = updated.filterIsInstance<InlineNode.Hyperlink>().single()
        assertEquals("https://example.com", link.target)
    }

    @Test
    fun `insert into a field edits the field result`() {
        val field = InlineNode.Field(
            kind = "PAGE",
            instruction = "PAGE",
            result = listOf(text("12"))
        )

        val updated = InlineTreeEditing.insertText(listOf(field), offset = 1, text = "3")

        val wrapper = updated.filterIsInstance<InlineNode.Field>().single()
        assertEquals("132", flatten(wrapper.result))
    }

    @Test
    fun `deletion inside a span keeps the span`() {
        val nodes = listOf(
            InlineNode.Span(children = listOf(text("bold text")), style = TextStyle(bold = true))
        )

        val updated = InlineTreeEditing.deleteRange(nodes, start = 4, end = 9)

        assertEquals("bold", flatten(updated))
        val span = updated.filterIsInstance<InlineNode.Span>().single()
        assertEquals(true, span.style.bold)
    }

    @Test
    fun `ruby base and text stay distinct through edits`() {
        val ruby = InlineNode.Ruby(
            base = listOf(text("kanji")),
            rubyText = listOf(text("ruby"))
        )

        val updated = InlineTreeEditing.insertText(listOf(text("a"), ruby), offset = 3, text = "!")

        val wrapper = updated.filterIsInstance<InlineNode.Ruby>().single()
        assertEquals("ka!nji", flatten(wrapper.base))
        assertEquals("ruby", flatten(wrapper.rubyText))
    }

    @Test
    fun `adjacent text with the same style is merged`() {
        val nodes = listOf(text("a"), text("b"))

        val updated = InlineTreeEditing.insertText(nodes, offset = 1, text = "X")

        assertEquals(1, updated.size)
        assertEquals("aXb", (updated.single() as InlineNode.Text).text)
    }

    @Test
    fun `length matches flattened text including nested results`() {
        val nodes = listOf(
            text("ab"),
            revision(text("cd")),
            contentControl(text("ef")),
            InlineNode.Field("PAGE", "PAGE", result = listOf(text("12")))
        )

        assertEquals(8, InlineTreeEditing.length(nodes))
        assertEquals(8, flatten(nodes).length)
    }
}
