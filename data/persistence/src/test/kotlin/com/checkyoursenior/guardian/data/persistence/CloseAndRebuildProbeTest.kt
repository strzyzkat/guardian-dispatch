package com.checkyoursenior.guardian.data.persistence

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloseAndRebuildProbeTest {
    @Test
    fun probe() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = GuardianDatabase.build(context, openHelperFactory = null)
        db.contacts().count()
        val file = context.getDatabasePath(GuardianDatabase.FILE_NAME)
        println("PROBE exists before close: ${file.exists()}")

        db.close()
        println("PROBE deleteDatabase: ${context.deleteDatabase(GuardianDatabase.FILE_NAME)}")
        println("PROBE exists after delete: ${file.exists()}")

        runCatching { db.contacts().count() }
            .onSuccess { println("PROBE reuse after close: OK ($it rows)") }
            .onFailure { println("PROBE reuse after close: ${it::class.simpleName}: ${it.message}") }

        val rebuilt = GuardianDatabase.build(context, openHelperFactory = null)
        runCatching { rebuilt.contacts().count() }
            .onSuccess { println("PROBE fresh instance after delete: OK ($it rows)") }
            .onFailure { println("PROBE fresh instance after delete: ${it::class.simpleName}: ${it.message}") }
        rebuilt.close()
    }
}
