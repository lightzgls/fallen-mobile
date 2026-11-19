package com.fallen.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

class WordPreviewTest {
    @Test fun fullLocalEntryShowsDefinitionInsteadOfHeadwordPronunciationAndExamples() {
        val entry = """
            competing
            [kəmˈpiːtɪŋ]
            tính từ
            cạnh tranh
            ★ unable to exist or be true at the same time
            không thể tồn tại hoặc đúng cùng một lúc
            Ví dụ
            There were several competing accounts.
        """.trimIndent()

        assertEquals("cạnh tranh", wordPreview("competing", entry))
    }

    @Test fun supportsEscapedNewlinesAndKalaMetadataSeparators() {
        assertEquals("hoàn thành", wordPreview("complete", "@complete\\n[kəmˈpliːt]#;#động từ\\nhoàn thành#"))
    }

    @Test fun preservesOrdinaryDefinitionsAndNormalizesWhitespace() {
        assertEquals("sự đặt chỗ trước", wordPreview("reservation", "  sự\tđặt\u00a0chỗ trước  "))
        assertEquals("and/or", wordPreview("or", "and/or"))
    }

    @Test fun skipsCaseInsensitiveHeadingsAndPartOfSpeechVariants() {
        assertEquals("những bước chân", wordPreview("steps", "STEPS\nDanh từ (số nhiều):\nnhững bước chân"))
        assertEquals("chạy nước rút", wordPreview("sprint", "sprint\n/sprɪnt/\nv.\nchạy nước rút"))
    }

    @Test fun metadataOnlyEntriesHaveNoInventedDefinition() {
        assertEquals("", wordPreview("sprint", "sprint\n/sprɪnt/\nđộng từ"))
        assertEquals("", wordPreview("sprint", ""))
    }
}
