package com.checkyoursenior.guardian.feature.home

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStatusIconTest {
    @Test
    fun `the four rows are four shapes, not three`() {
        val shapes = HomeStatus.entries.associateWith { iconFor(it).outline() }

        val shared = shapes.entries
            .groupBy({ it.value }, { it.key })
            .values
            .filter { it.size > 1 }

        assertEquals(
            "these rows are drawn with the same shape and differ only by colour: $shared",
            emptyList<List<HomeStatus>>(),
            shared,
        )
    }

    @Test
    fun `every row has a mark to see`() {
        HomeStatus.entries.forEach { status ->
            assertEquals("$status has no outline to draw", false, iconFor(status).outline().isEmpty())
        }
    }

    private fun ImageVector.outline(): List<PathNode> = root.flatten()

    private fun VectorGroup.flatten(): List<PathNode> = flatMap { node: VectorNode ->
        when (node) {
            is VectorPath -> node.pathData
            is VectorGroup -> node.flatten()
        }
    }
}
