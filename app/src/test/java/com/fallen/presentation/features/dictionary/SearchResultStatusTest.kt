package com.fallen.presentation.features.dictionary

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchResultStatusTest {
    @Test fun emptySearchShowsLoadingInsteadOfZeroResults() {
        assertEquals("Đang tìm…", searchResultStatus(history = false, count = 0, searching = true, hasMore = false, failed = false))
    }

    @Test fun paginationDescribesLoadedCountAsPartial() {
        assertEquals("12 mục đã tải · đang tải thêm", searchResultStatus(history = false, count = 12, searching = true, hasMore = true, failed = false))
    }

    @Test fun failedEmptySearchDoesNotClaimThereAreZeroResults() {
        assertEquals("Chưa tải được kết quả", searchResultStatus(history = false, count = 0, searching = false, hasMore = false, failed = true))
    }
}