package com.rcmiku.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongMultiSelectControllerTest {

    @Test
    fun enterToggleSelectAllClearAndExit_workCorrectly() {
        val controller = MultiSelectController<Long>()
        assertFalse(controller.isActive)

        // Ignored when inactive
        controller.toggle(1L)
        assertTrue(controller.selectedKeys.isEmpty())

        // Enter with initial item
        controller.enter(10L)
        assertTrue(controller.isActive)
        assertEquals(setOf(10L), controller.selectedKeys)

        // Toggle add & remove
        controller.toggle(20L)
        assertEquals(setOf(10L, 20L), controller.selectedKeys)
        controller.toggle(10L)
        assertEquals(setOf(20L), controller.selectedKeys)

        // Select all & toggle off
        val all = listOf(10L, 20L, 30L)
        controller.toggleSelectAll(all)
        assertEquals(setOf(10L, 20L, 30L), controller.selectedKeys)
        controller.toggleSelectAll(all)
        assertTrue(controller.selectedKeys.isEmpty())

        // Select all then clear then exit
        controller.selectAll(all)
        assertEquals(3, controller.selectedKeys.size)
        controller.clear()
        assertTrue(controller.selectedKeys.isEmpty())
        controller.toggle(30L)
        controller.exit()
        assertFalse(controller.isActive)
        assertTrue(controller.selectedKeys.isEmpty())
    }
}
