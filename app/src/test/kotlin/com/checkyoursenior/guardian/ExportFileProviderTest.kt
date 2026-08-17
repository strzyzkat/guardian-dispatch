package com.checkyoursenior.guardian

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.checkyoursenior.guardian.service.AndroidExportFiles
import com.checkyoursenior.guardian.service.PersistenceModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ExportFileProviderTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private val authority = context.packageName + AndroidExportFiles.AUTHORITY_SUFFIX

    @Test
    fun `the two declared roots resolve, and nothing else in app-private storage does`() {
        val trace = File(context.filesDir, "${PersistenceModule.TRACE_DIRECTORY}/1000-incident-1.imut")
        val metadata = File(context.cacheDir, "${AndroidExportFiles.EXPORT_DIRECTORY}/guardian-x.json")
        listOf(trace, metadata).forEach {
            it.parentFile?.mkdirs()
            it.writeText("x")
        }

        listOf(trace, metadata).forEach { shareable ->
            val uri = FileProvider.getUriForFile(context, authority, shareable)
            assertEquals("content", uri.scheme)
            assertEquals(authority, uri.authority)
        }

        listOf(
            File(context.filesDir, "../databases/guardian.db"),
            File(context.filesDir, "../shared_prefs/guardian-keys.xml"),
            File(context.filesDir, "notes.txt"),
            File(context.cacheDir, "somewhere-else.json"),
        ).forEach { forbidden ->
            assertThrows(
                "$forbidden is shareable which it should not be",
                IllegalArgumentException::class.java,
            ) { FileProvider.getUriForFile(context, authority, forbidden) }
        }
    }

    @Test
    fun `the authority the code builds is the one the manifest declares`() {
        val declared =
            context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)

        assertNotNull("no provider is registered for $authority", declared)
        assertEquals(FileProvider::class.java.name, declared?.name)
        assertTrue(
            "the <paths> resource is what the provider is useless without",
            declared?.metaData?.getInt("android.support.FILE_PROVIDER_PATHS", 0) != 0,
        )
    }

    @Test
    fun `the provider is not exported and grants URIs one at a time`() {
        val declared = requireNotNull(context.packageManager.resolveContentProvider(authority, 0))

        assertFalse("an exported provider is a directory listing for any app", declared.exported)
        assertTrue(declared.grantUriPermissions)
        assertEquals(
            "no permission is declared, because nothing may reach this except through a grant",
            null,
            declared.readPermission,
        )
    }
}
