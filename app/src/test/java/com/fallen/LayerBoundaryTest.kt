package com.fallen

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the dependency direction of the packages under src/main:
 * presentation and platform never reach into data, domain stays free of Android and Firebase,
 * and data never reaches into presentation. Only `app` (the composition root) wires them together.
 */
class LayerBoundaryTest {
    private val root = File("src/main/java/com/fallen")

    private fun violations(layer: String, forbidden: List<String>): List<String> {
        val folder = File(root, layer)
        check(folder.isDirectory) { "Missing ${folder.path}; run the test from the app module" }
        return folder.walkTopDown().filter { it.extension == "kt" || it.extension == "java" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val code = line.substringBefore("//")
                forbidden.firstOrNull { it in code }?.let { "${file.relativeTo(root).path}:${index + 1} uses $it" }
            }
        }.toList()
    }

    private fun assertClean(layer: String, vararg forbidden: String) {
        val found = violations(layer, forbidden.toList())
        assertTrue("$layer must not depend on ${forbidden.joinToString()}:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test fun presentationDoesNotUseData() = assertClean("presentation", "com.fallen.data.")

    @Test fun platformDoesNotUseDataOrPresentation() = assertClean("platform", "com.fallen.data.", "com.fallen.presentation.")

    @Test fun domainIsPlainKotlin() = assertClean(
        "domain", "import android.", "import androidx.", "import com.google.", "com.fallen.data.", "com.fallen.presentation.",
    )

    @Test fun dataDoesNotUsePresentation() = assertClean("data", "com.fallen.presentation.")
}
