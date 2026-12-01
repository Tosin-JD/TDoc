package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Resolved bookmark destination for in-document navigation and TOC/export integration.
 */
data class BookmarkTarget(
    val id: String,
    val name: String,
    val elementIndex: Int,
    val pageIndex: Int?
)

/**
 * Resolved field occurrence for field inspection, mail-merge, or export integration.
 */
data class FieldTarget(
    val type: String,
    val instruction: String,
    val elementIndex: Int,
    val pageIndex: Int?
)

/**
 * Builds a navigation index of bookmarks and fields from [DocumentData], optionally
 * mapping each entry to its paginated [PageModel] index.
 */
object DocumentNavigationIndex {

    fun bookmarks(
        data: DocumentData,
        pages: List<PageModel> = emptyList()
    ): List<BookmarkTarget> {
        val pageById = elementIdToPageIndex(pages)
        return data.elements.mapIndexedNotNull { index, element ->
            val bookmark = element as? DocumentElement.Bookmark ?: return@mapIndexedNotNull null
            BookmarkTarget(
                id = bookmark.info.id,
                name = bookmark.info.name.ifBlank { bookmark.info.id },
                elementIndex = index,
                pageIndex = pageById[element.id]
            )
        }
    }

    fun fields(
        data: DocumentData,
        pages: List<PageModel> = emptyList()
    ): List<FieldTarget> {
        val pageById = elementIdToPageIndex(pages)
        return data.elements.mapIndexedNotNull { index, element ->
            val field = element as? DocumentElement.Field ?: return@mapIndexedNotNull null
            FieldTarget(
                type = field.info.type,
                instruction = field.info.instruction,
                elementIndex = index,
                pageIndex = pageById[element.id]
            )
        }
    }

    private fun elementIdToPageIndex(pages: List<PageModel>): Map<String, Int> {
        if (pages.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, Int>()
        pages.forEach { page ->
            page.elements.forEach { positioned ->
                map.putIfAbsent(positioned.elementId, page.index)
            }
        }
        return map
    }
}
