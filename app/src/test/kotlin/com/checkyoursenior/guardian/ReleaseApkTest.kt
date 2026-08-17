package com.checkyoursenior.guardian

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ReleaseApkTest {
    @Test
    fun `the release build keeps no sensor injection classes`() {
        val mapping = mappingFile()
        assumeTrue(NO_BUILD, mapping != null || releaseApk() != null)

        if (mapping != null) {
            val kept = mapping.readLines().filter { INJECTION_PACKAGE in it }
            assertTrue(
                "R8 kept ${kept.size} reference(s) to the sample-injection endpoint in the " +
                    "release build. A shipped fall detector whose sensor stack can be replaced from " +
                    "outside is a threat with a row nobody wrote. First: " +
                    kept.firstOrNull(),
                kept.isEmpty(),
            )
        } else {
            assertFalse(
                "the unminified release APK carries the sample-injection endpoint",
                dexBytes().contains(INJECTION_PACKAGE.replace('.', '/'))
            )
        }
    }

    @Test
    fun `the absence check can find a class that R8 renamed`() {
        val mapping = mappingFile()
        assumeTrue(NO_BUILD, mapping != null)

        val renamed = requireNotNull(mapping).readLines()
            .filter { it.startsWith("com.checkyoursenior.guardian.") && " -> " in it }
            .filter { line -> line.substringAfter(" -> ").trim().trimEnd(':') != line.substringBefore(" -> ").trim() }

        assertTrue(
            "no Guardian class in mapping.txt was renamed, so this file is not telling us what we " +
                "think it is and the absence assertion above proves nothing",
            renamed.isNotEmpty(),
        )
    }

    private fun mappingFile(): File? =
        File("build/outputs/mapping/release/mapping.txt").takeIf { it.isFile }

    private fun releaseApk(): File? =
        File("build/outputs/apk/release").listFiles()?.firstOrNull { it.extension == "apk" }

    private fun dexBytes(): String {
        val apk = requireNotNull(releaseApk())
        return ZipFile(apk).use { zip ->
            zip.entries().asSequence()
                .filter { it.name.endsWith(".dex") }
                .joinToString("") { entry ->
                    zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                }
        }
    }

    private companion object {
        const val INJECTION_PACKAGE = "com.checkyoursenior.guardian.sensing.injection"

        const val NO_BUILD = "no release build on disk — run ./gradlew assembleRelease."
    }
}
