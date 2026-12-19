package com.fallen

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the dependency direction of the packages under src/main:
 * presentation and platform never reach into data, domain stays free of Android and Firebase,
 * and data never reaches into presentation. Only `app` (the composition root) wires them together.
 * Inside data, only remote and sync may call the backend, so no screen can come to wait for it.
 */
class LayerBoundaryTest {
    private val root = File("src/main/java/com/fallen")

    private fun violations(layer: String, forbidden: List<String>, allowed: List<String> = emptyList()): List<String> {
        val folder = File(root, layer)
        check(folder.isDirectory) { "Missing ${folder.path}; run the test from the app module" }
        return folder.walkTopDown().onEnter { it.relativeTo(root).invariantSeparatorsPath !in allowed }
            .filter { it.extension == "kt" || it.extension == "java" }.flatMap { file ->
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

    @Test fun onlyRemoteAndSyncCallTheBackend() {
        val found = violations("data", listOf("LearningCallable", "import com.google.firebase.", "com.fallen.data.remote."), listOf("data/remote", "data/sync"))
        assertTrue("Only data/remote and data/sync may call the backend:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test fun onlySyncCombinesTheStores() {
        val found = violations("data", listOf("com.fallen.data.sync."), listOf("data/sync"))
        assertTrue("The stores must not know about syncing:\n" + found.joinToString("\n"), found.isEmpty())
    }

    /** A test lives in the package of the code it tests; `app` holds journeys across features and `testing` shared helpers. */
    @Test fun testsFollowThePackagesOfTheCode() {
        val packages = root.walkTopDown().filter { it.isDirectory }.map { it.relativeTo(root).invariantSeparatorsPath }.toSet()
        val strays = listOf("test", "androidTest").map { File("src/$it/java/com/fallen") }.flatMap { tests ->
            tests.walkTopDown().filter { it.extension == "kt" }.map { it.parentFile.relativeTo(tests).invariantSeparatorsPath }
                .filter { it != "testing" && it !in packages }
        }.distinct()
        assertTrue("Tests without code in the same package: $strays", strays.isEmpty())
    }
}
