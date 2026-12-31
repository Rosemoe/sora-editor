package io.github.rosemoe.sora.langs.configuration

import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import io.github.rosemoe.sora.langs.configuration.regex.RegexProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RegExPatternTest {

    private var originalFallback: RegexProvider? = null

    @Before
    fun isolateFallback() {
        originalFallback = RegExPattern.getFallbackProvider()
        RegExPattern.setFallbackProvider(null)
    }

    @After
    fun restoreFallback() {
        RegExPattern.setFallbackProvider(originalFallback)
    }

    @Test
    fun javaProviderMatchesFullyPartiallyAndHonoursFlags() {
        val pattern = RegExPattern.of("^foo\\s+bar$")
        assertTrue(pattern.matchesFully("foo   bar"))
        assertFalse(pattern.matchesFully("x foo bar"))
        assertTrue(RegExPattern.of("bar").matchesPartially("foo bar baz"))
        assertFalse(RegExPattern.of("^bar").matchesPartially("foo bar baz"))
        assertEquals("^foo\\s+bar$", pattern.toString())

        assertTrue(RegExPattern.of("^abc$", "i").matchesFully("AbC"))
        assertTrue(RegExPattern.of("^foo$", "m").matchesPartially("bar\nfoo"))
        assertTrue(RegExPattern.of("a.b", "s").matchesFully("a\nb"))
    }

    @Test
    fun invalidPatternReturnsNullOrThrows() {
        assertNull(RegExPattern.ofNullable("("))
        try {
            RegExPattern.of("(")
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertNotNull(expected.message)
        }
    }

    @Test
    fun fallbackProviderIsOnlyUsedWhenJavaCompilationFails() {
        var fallbackCalls = 0
        RegExPattern.setFallbackProvider(object : RegexProvider {
            override fun compile(pattern: String, flags: String?): RegExPattern {
                fallbackCalls++
                return object : RegExPattern() {
                    override val pattern: String = pattern
                    override fun matchesFully(text: String): Boolean = text == "fallback"
                    override fun matchesPartially(text: String): Boolean = text.contains("fallback")
                }
            }
        })

        assertTrue(RegExPattern.of("foo").matchesFully("foo"))
        assertEquals(0, fallbackCalls)

        val fallback = RegExPattern.of("(", null)
        assertEquals(1, fallbackCalls)
        assertEquals("(", fallback.pattern)
        assertTrue(fallback.matchesFully("fallback"))
        assertTrue(fallback.matchesPartially("x fallback y"))
    }
}
