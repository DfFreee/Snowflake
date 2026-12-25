package com.rcmiku.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueKeyResolverTest {

    @Test
    fun `distinct media ids stay unchanged`() {
        assertEquals(
            listOf("100", "200", "local:3"),
            buildUniqueQueueKeys(listOf("100", "200", "local:3"))
        )
    }

    @Test
    fun `duplicate media ids receive unique deterministic keys`() {
        val keys = buildUniqueQueueKeys(listOf("100", "200", "100", "100", "200"))
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(listOf("100", "200", "100#dup_1", "100#dup_2", "200#dup_1"), keys)
    }
}
