// Minimal stand-in for JUnit 4, used ONLY by tools/verify when JUnit can't be downloaded.
// The real build uses junit:junit via Gradle.
package org.junit

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Test

object Assert {
    @JvmStatic fun fail(msg: String = "failed"): Nothing = throw AssertionError(msg)
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) fail("expected true") }
    @JvmStatic fun assertTrue(msg: String, c: Boolean) { if (!c) fail(msg) }
    @JvmStatic fun assertFalse(c: Boolean) { if (c) fail("expected false") }
    @JvmStatic fun assertFalse(msg: String, c: Boolean) { if (c) fail(msg) }
    @JvmStatic fun assertEquals(e: Any?, a: Any?) { if (e != a) fail("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(msg: String, e: Any?, a: Any?) { if (e != a) fail("$msg: expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Long, a: Long) { if (e != a) fail("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Float, a: Float, d: Float) { if (Math.abs(e - a) > d) fail("expected <$e> but was <$a>") }
    @JvmStatic fun assertEquals(e: Double, a: Double, d: Double) { if (Math.abs(e - a) > d) fail("expected <$e> but was <$a>") }
}
