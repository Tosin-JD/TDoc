package com.tosin.docprocessor.data.writer.rtf

/**
 * Per-writer diagnostic sink. The warning list is snapshotted on read and
 * reset at the start of every [reset]-delimited write.
 */
internal class RtfWriteSession {
    private val warningList = mutableListOf<String>()
    val warnings: List<String> get() = warningList.toList()

    fun reset() {
        warningList.clear()
    }

    fun warnOnce(key: String, message: String) {
        if (warningList.none { it.startsWith(message.take(20)) }) {
            warningList += message
        }
    }
}
