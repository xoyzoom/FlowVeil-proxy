package com.v2ray.ang.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

class PickSetTest {
    @Test
    fun toggleAddsThenRemoves() {
        val one = PickSet.toggle(emptySet(), "a")
        assertEquals(setOf("a"), one)
        assertEquals(setOf("a", "b"), PickSet.toggle(one, "b"))
        assertEquals(emptySet<String>(), PickSet.toggle(one, "a"))
    }
}
