package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingIntentPolicyTest {

    @Test
    fun `view intent opens its data uri`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.VIEW",
            dataString = "content://com.example.provider/document/42"
        )

        assertEquals(IncomingIntentPolicy.Action.VIEW, request.action)
        assertTrue(request.isOpenable)
        assertEquals("content://com.example.provider/document/42", request.primaryUri)
    }

    @Test
    fun `send intent opens the shared stream`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.SEND",
            dataString = null,
            streamExtras = listOf("content://com.example.provider/document/7")
        )

        assertEquals(IncomingIntentPolicy.Action.SEND, request.action)
        assertEquals("content://com.example.provider/document/7", request.primaryUri)
    }

    @Test
    fun `send multiple keeps every stream in order and drops duplicates`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.SEND_MULTIPLE",
            dataString = null,
            streamExtras = listOf(
                "content://provider/a.docx",
                "content://provider/b.odt",
                "content://provider/a.docx"
            )
        )

        assertEquals(IncomingIntentPolicy.Action.SEND_MULTIPLE, request.action)
        assertEquals(
            listOf("content://provider/a.docx", "content://provider/b.odt"),
            request.uris
        )
        assertEquals(listOf("content://provider/b.odt"), request.remainingUris)
        assertTrue(request.hasExtras)
    }

    @Test
    fun `single uri share has no extras`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.SEND",
            dataString = null,
            streamExtras = listOf("content://provider/only.docx")
        )

        assertFalse(request.hasExtras)
        assertTrue(request.remainingUris.isEmpty())
    }

    @Test
    fun `unsupported schemes and blank values are ignored`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.VIEW",
            dataString = "https://example.com/doc.docx",
            streamExtras = listOf(null, "   ", "file:///sdcard/Download/report.docx")
        )

        assertEquals(listOf("file:///sdcard/Download/report.docx"), request.uris)
    }

    @Test
    fun `unknown action is not openable`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.EDIT",
            dataString = "content://provider/document/1"
        )

        assertEquals(IncomingIntentPolicy.Action.UNSUPPORTED, request.action)
        assertFalse(request.isOpenable)
        assertNull(request.primaryUri)
    }

    @Test
    fun `action with no usable uri is not openable`() {
        val request = IncomingIntentPolicy.resolve(
            action = "android.intent.action.SEND",
            dataString = null,
            streamExtras = emptyList()
        )

        assertFalse(request.isOpenable)
        assertNull(request.primaryUri)
    }
}
