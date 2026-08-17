package com.checkyoursenior.guardian.feature.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.service.MonitorDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeCopyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun resolve(id: Int): String = context.getString(id)

    @Test
    fun `every MonitorDetail has its own sentence`() {
        val seen = mutableSetOf<String>()
        for (detail in MonitorDetail.entries) {
            val text = resolve(sentenceFor(detail))
            assertTrue("$detail renders an empty sentence", text.isNotBlank())
            seen += text
        }
        assertEquals("two details share a sentence", MonitorDetail.entries.size, seen.size)
    }

    @Test
    fun `every SetupGap has its own sentence`() {
        val seen = mutableSetOf<String>()
        for (gap in SetupGap.entries) {
            val text = resolve(sentenceFor(gap))
            assertTrue("$gap renders an empty sentence", text.isNotBlank())
            seen += text
        }
        assertEquals("two gaps share a sentence", SetupGap.entries.size, seen.size)
    }

    @Test
    fun `every SelfTestBlocker has its own sentence`() {
        val seen = mutableSetOf<String>()
        for (blocker in SelfTestBlocker.entries) {
            val text = resolve(sentenceFor(blocker))
            assertTrue("$blocker renders an empty sentence", text.isNotBlank())
            seen += text
        }
        assertEquals("two blockers share a sentence", SelfTestBlocker.entries.size, seen.size)
    }
}
