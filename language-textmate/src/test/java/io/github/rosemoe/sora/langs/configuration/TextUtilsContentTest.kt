package io.github.rosemoe.sora.langs.configuration

import io.github.rosemoe.sora.langs.configuration.utils.TextUtils
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextUtilsContentTest {

    @Test
    fun textUtilsReadsIndentationAndBlankLinesFromContent() {
        val content = Content("  first\n\n\tsecond\nlast")
        assertEquals("  ", TextUtils.getIndentationAtPosition(content, 2))
        assertEquals("", TextUtils.getIndentationAtPosition(content, 8))
        assertEquals("\t", TextUtils.getIndentationAtPosition(content, 10))
        assertEquals("\t", TextUtils.getIndentationAtPosition(content, 12))
        assertTrue(TextUtils.isBlankLine(content, 1))
        assertFalse(TextUtils.isBlankLine(content, 0))
        assertFalse(TextUtils.isBlankLine(content, 2))
        assertEquals("  ", TextUtils.getLinePrefixingWhitespaceAtPosition(content, CharPosition(0, 5, 5)))
        assertEquals("\t", TextUtils.getLinePrefixingWhitespaceAtPosition(content, CharPosition(2, 3, 12)))
    }
}
