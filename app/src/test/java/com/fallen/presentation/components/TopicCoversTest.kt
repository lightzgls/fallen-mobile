package com.fallen.presentation.components

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopicCoversTest {
    @Test fun everyBundledCoverBelongsToItsOwnTopic() {
        val photos = File("src/main/assets/figma").listFiles { file -> file.name.startsWith("topic-") }.orEmpty()
        assertEquals(17, photos.size)
        photos.forEach { photo ->
            assertEquals(photo.name, topicCover(photo.nameWithoutExtension.removePrefix("topic-")))
        }
        assertEquals(photos.size, photos.map { it.readBytes().contentHashCode() }.toSet().size)
        assertNull(topicCover("unknown"))
    }
}
