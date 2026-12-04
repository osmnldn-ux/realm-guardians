package com.realmguardians.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MiniJsonTest {
    @Test
    fun parsesNestedStructuresAndComments() {
        val o = MiniJson.parseObject(
            """
            // header comment
            { "a": 1, "b": [true, false, null], "c": { "d": "x\"yA" }, "e": -2.5e1, }
            """.trimIndent(), "t"
        )
        assertEquals(1, o.int("a"))
        assertEquals(3, o.arr("b").size)
        assertEquals("x\"yA", o.obj("c").str("d"))
        assertEquals(-25f, o.float("e"), 0.0001f)
        assertEquals(7, o.int("missing", 7))
    }

    @Test
    fun keepsArabicText() {
        val o = MiniJson.parseObject("{\"name\": \"حُماة المملكة\"}", "t")
        assertEquals("حُماة المملكة", o.str("name"))
    }

    @Test
    fun reportsLineOfSyntaxError() {
        try {
            MiniJson.parse("{\n \"a\": 1,\n \"b\" 2 }")
            fail("expected error")
        } catch (e: JsonError) {
            assertTrue(e.message!!, e.message!!.contains("line 3"))
        }
    }

    @Test
    fun rejectsDuplicateKeysAndMissingFields() {
        try { MiniJson.parse("{\"a\":1,\"a\":2}"); fail() } catch (_: JsonError) {}
        val o = MiniJson.parseObject("{}", "file.json")
        try { o.str("id"); fail() } catch (e: JsonError) { assertTrue(e.message!!.contains("file.json")) }
    }

    @Test
    fun rngIsDeterministic() {
        val a = Rng(42); val b = Rng(42)
        repeat(100) { assertEquals(a.nextInt(), b.nextInt()) }
        val r = Rng(7)
        repeat(1000) { val f = r.nextFloat(); assertTrue(f >= 0f && f < 1f) }
    }
}
