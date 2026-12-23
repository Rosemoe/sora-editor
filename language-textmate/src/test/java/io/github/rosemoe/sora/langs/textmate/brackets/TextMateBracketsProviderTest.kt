/*******************************************************************************
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *     This library is free software; you can redistribute it and/or
 *     modify it under the terms of the GNU Lesser General Public
 *     License as published by the Free Software Foundation; either
 *     version 2.1 of the License, or (at your option) any later version.
 *
 *     This library is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 *     Lesser General Public License for more details.
 *
 *     You should have received a copy of the GNU Lesser General Public
 *     License along with this library; if not, write to the Free Software
 *     Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 *     USA
 ******************************************************************************/
package io.github.rosemoe.sora.langs.textmate.brackets

import io.github.rosemoe.sora.lang.brackets.BracketsProvider
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.SpanFactory
import io.github.rosemoe.sora.lang.styling.Spans
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.util.IntPair
import org.eclipse.tm4e.core.internal.grammar.tokenattrs.StandardTokenType
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader
import kotlin.random.Random

class TextMateBracketsProviderTest {

    private data class ColorizedBracket(
        val startLine: Int,
        val startCol: Int,
        val endLine: Int,
        val endCol: Int,
        val level: Int
    )

    private fun loadConfig(json: String): LanguageConfiguration =
        requireNotNull(LanguageConfiguration.load(StringReader(json)))

    private fun defaultConfig(): LanguageConfiguration = loadConfig(
        """
        {
          "brackets": [["{", "}"], ["[", "]"], ["(", ")"]]
        }
        """.trimIndent()
    )

    private fun buildPlainSpans(content: Content): Spans {
        val builder = MappedSpans.Builder(content.lineCount)
        for (line in 0 until content.lineCount) {
            val span = SpanFactory.obtainNoExt(0, TextStyle.makeStyle(0))
            span.extra = StandardTokenType.Other
            builder.add(line, span)
        }
        builder.determine(content.lineCount - 1)
        return builder.build()
    }

    private fun buildSpansWithStringsAndComments(content: Content): Spans {
        val builder = MappedSpans.Builder(content.lineCount)
        for (line in 0 until content.lineCount) {
            val text = content.getLineString(line)
            var i = 0
            var curStart = 0
            var curType = StandardTokenType.Other
            val lineSpans = ArrayList<Pair<Int, Int>>()
            while (i < text.length) {
                val c = text[i]
                if (c == '/' && i + 1 < text.length && text[i + 1] == '/') {
                    if (i > curStart) lineSpans.add(curStart to curType)
                    lineSpans.add(i to StandardTokenType.Comment)
                    curStart = text.length
                    break
                } else if (c == '"') {
                    if (i > curStart) lineSpans.add(curStart to curType)
                    val strStart = i
                    i++
                    while (i < text.length && text[i] != '"') i++
                    if (i < text.length) i++
                    lineSpans.add(strStart to StandardTokenType.String)
                    curStart = i
                    curType = StandardTokenType.Other
                } else {
                    i++
                }
            }
            if (curStart < text.length || lineSpans.isEmpty()) {
                lineSpans.add(curStart to curType)
            }
            for ((col, type) in lineSpans) {
                val span = SpanFactory.obtainNoExt(col, TextStyle.makeStyle(0))
                span.extra = type
                builder.add(line, span)
            }
        }
        builder.determine(content.lineCount - 1)
        return builder.build()
    }

    private fun collectAll(provider: TextMateBracketsProvider, content: Content): List<ColorizedBracket> {
        val result = ArrayList<ColorizedBracket>()
        provider.forEachColorizedBracket(content, 0, content.lineCount - 1) { sl, sc, el, ec, lvl ->
            result.add(ColorizedBracket(sl, sc, el, ec, lvl))
        }
        return result
    }

    private fun collectRange(
        provider: TextMateBracketsProvider,
        content: Content,
        startLine: Int,
        endLine: Int
    ): List<ColorizedBracket> {
        val result = ArrayList<ColorizedBracket>()
        provider.forEachColorizedBracket(content, startLine, endLine) { sl, sc, el, ec, lvl ->
            result.add(ColorizedBracket(sl, sc, el, ec, lvl))
        }
        return result
    }

    private fun fullUpdate(provider: TextMateBracketsProvider, content: Content, spans: Spans = buildPlainSpans(content)) {
        provider.update(content, spans, content.documentVersion, -1L, -1L, -1L, 0, content.lineCount - 1)
    }

    @Test
    fun `nesting levels and pair matching work on nested multiline code`() {
        val content = Content(
            """
            class A {
                void f(int[] x) {
                    g(h(1));
                }
            }
            """.trimIndent()
        )
        val provider = TextMateBracketsProvider(defaultConfig())
        fullUpdate(provider, content)

        assertTrue(provider.isReadyFor(content))
        val brackets = collectAll(provider, content)
        assertEquals(
            listOf(
                ColorizedBracket(0, 8, 0, 9, 0),    // class {
                ColorizedBracket(1, 10, 1, 11, 1),  // f(
                ColorizedBracket(1, 14, 1, 15, 2),  // [
                ColorizedBracket(1, 15, 1, 16, 2),  // ]
                ColorizedBracket(1, 18, 1, 19, 1),  // )
                ColorizedBracket(1, 20, 1, 21, 1),  // method {
                ColorizedBracket(2, 9, 2, 10, 2),   // g(
                ColorizedBracket(2, 11, 2, 12, 3),  // h(
                ColorizedBracket(2, 13, 2, 14, 3),  // )
                ColorizedBracket(2, 14, 2, 15, 2),  // )
                ColorizedBracket(3, 4, 3, 5, 1),    // method }
                ColorizedBracket(4, 0, 4, 1, 0)     // class }
            ),
            brackets
        )

        val openClassIdx = content.getCharIndex(0, 8)
        val closeClassIdx = content.getCharIndex(4, 0)
        val pairAtOpen = provider.getPairedBracketAt(content, openClassIdx)
        assertNotNull(pairAtOpen)
        assertEquals(openClassIdx, pairAtOpen!!.leftIndex)
        assertEquals(1, pairAtOpen.leftLength)
        assertEquals(closeClassIdx, pairAtOpen.rightIndex)
        assertEquals(1, pairAtOpen.rightLength)
        assertEquals(0, pairAtOpen.level)

        val pairAtClose = provider.getPairedBracketAt(content, closeClassIdx + 1)
        assertNotNull(pairAtClose)
        assertEquals(openClassIdx, pairAtClose!!.leftIndex)
        assertEquals(closeClassIdx, pairAtClose.rightIndex)
    }

    @Test
    fun `ignores brackets inside strings and comments`() {
        val content = Content(
            """
            void f() {
                String s = "{[("; // )]}
            }
            """.trimIndent()
        )
        val provider = TextMateBracketsProvider(defaultConfig())
        fullUpdate(provider, content, buildSpansWithStringsAndComments(content))

        val brackets = collectAll(provider, content)
        assertEquals(
            listOf(
                ColorizedBracket(0, 6, 0, 7, 0),
                ColorizedBracket(0, 7, 0, 8, 0),
                ColorizedBracket(0, 9, 0, 10, 0),
                ColorizedBracket(2, 0, 2, 1, 0)
            ),
            brackets
        )
        assertNull(provider.getPairedBracketAt(content, content.getCharIndex(1, 16)))
    }

    @Test
    fun `explicit empty colorizedBracketPairs disables colorization while keeping matching`() {
        val cfg = loadConfig(
            """
            {
              "brackets": [["{", "}"], ["(", ")"]],
              "colorizedBracketPairs": []
            }
            """.trimIndent()
        )
        val content = Content("void f() { }")
        val provider = TextMateBracketsProvider(cfg)
        fullUpdate(provider, content)
        assertTrue(collectAll(provider, content).isEmpty())
        assertNotNull(provider.getPairedBracketAt(content, 6))
    }

    @Test
    fun `colorizedBracketPairs overrides brackets list`() {
        val cfg = loadConfig(
            """
            {
              "brackets": [["{", "}"], ["(", ")"]],
              "colorizedBracketPairs": [["{", "}"]]
            }
            """.trimIndent()
        )
        val content = Content("void f() { a(); }")
        val provider = TextMateBracketsProvider(cfg)
        fullUpdate(provider, content)
        val brackets = collectAll(provider, content)
        assertEquals(
            listOf(
                ColorizedBracket(0, 9, 0, 10, 0),
                ColorizedBracket(0, 16, 0, 17, 0)
            ),
            brackets
        )
    }

    @Test
    fun `incremental edits match fresh full parse across randomized single and multiline edits`() {
        val sb = StringBuilder()
        for (i in 0 until 120) {
            sb.append("void m").append(i).append("(int a) {\n")
            sb.append("    int[] arr = new int[]{ (a + 1), [2] }; // comment (\n")
            sb.append("    String s = \"{(}\";\n")
            sb.append("}\n")
        }
        val content = Content(sb.toString())
        val incremental = TextMateBracketsProvider(defaultConfig())
        fullUpdate(incremental, content, buildSpansWithStringsAndComments(content))

        val rng = Random(42)
        val snippets = arrayOf(
            "(", ")", "{", "}", "[", "]",
            "()", "{ a(b) }", "\n{\n  x();\n}\n",
            "\"(\"", "// {\n", "abc", "\n"
        )

        for (step in 0 until 80) {
            val isInsert = content.length < 200 || rng.nextBoolean()
            val editStart: Long
            val editOldEnd: Long
            val editNewEnd: Long
            val updatedStartLine: Int
            val updatedEndLine: Int

            if (isInsert) {
                val line = rng.nextInt(content.lineCount)
                val col = rng.nextInt(content.getColumnCount(line) + 1)
                val text = snippets[rng.nextInt(snippets.size)]
                val beforeLines = content.lineCount
                editStart = IntPair.pack(line, col)
                editOldEnd = editStart
                content.insert(line, col, text)
                val addedLines = content.lineCount - beforeLines
                val endLine = line + addedLines
                val endCol = if (addedLines == 0) col + text.length else text.length - text.lastIndexOf('\n') - 1
                editNewEnd = IntPair.pack(endLine, endCol)
                updatedStartLine = line
                updatedEndLine = endLine
            } else {
                val sLine = rng.nextInt(content.lineCount)
                val sCol = rng.nextInt(content.getColumnCount(sLine) + 1)
                val eLine = (sLine + rng.nextInt(4)).coerceAtMost(content.lineCount - 1)
                val eCol = if (eLine == sLine) {
                    (sCol + rng.nextInt(12)).coerceAtMost(content.getColumnCount(eLine))
                } else {
                    rng.nextInt(content.getColumnCount(eLine) + 1)
                }
                if (sLine == eLine && sCol == eCol) continue
                editStart = IntPair.pack(sLine, sCol)
                editOldEnd = IntPair.pack(eLine, eCol)
                editNewEnd = editStart
                content.delete(sLine, sCol, eLine, eCol)
                updatedStartLine = sLine
                updatedEndLine = sLine
            }

            assertFalse("stale snapshot must report not ready", incremental.isReadyFor(content))

            val spans = buildSpansWithStringsAndComments(content)
            incremental.update(
                content,
                spans,
                content.documentVersion,
                editStart,
                editOldEnd,
                editNewEnd,
                updatedStartLine,
                updatedEndLine
            )
            assertTrue(incremental.isReadyFor(content))

            val fresh = TextMateBracketsProvider(defaultConfig())
            fullUpdate(fresh, content, spans)

            val expected = collectAll(fresh, content)
            val actual = collectAll(incremental, content)
            assertEquals("Mismatch at step $step", expected, actual)

            val winStart = rng.nextInt(content.lineCount)
            val winEnd = (winStart + 20).coerceAtMost(content.lineCount - 1)
            assertEquals(
                "Window mismatch at step $step [$winStart..$winEnd]",
                collectRange(fresh, content, winStart, winEnd),
                collectRange(incremental, content, winStart, winEnd)
            )
        }
    }

    @Test
    fun `deleting first closing brace shifts remaining closers immediately and re-closing recovers`() {
        val content = Content("{\n{\n{\n}\n}\n}")
        val provider = TextMateBracketsProvider(defaultConfig())
        fullUpdate(provider, content)

        assertEquals(
            listOf(
                ColorizedBracket(0, 0, 0, 1, 0),
                ColorizedBracket(1, 0, 1, 1, 1),
                ColorizedBracket(2, 0, 2, 1, 2),
                ColorizedBracket(3, 0, 3, 1, 2),
                ColorizedBracket(4, 0, 4, 1, 1),
                ColorizedBracket(5, 0, 5, 1, 0)
            ),
            collectAll(provider, content)
        )

        // Delete first '}' on line 3
        content.delete(3, 0, 3, 1)
        provider.update(
            content,
            buildPlainSpans(content),
            content.documentVersion,
            IntPair.pack(3, 0),
            IntPair.pack(3, 1),
            IntPair.pack(3, 0),
            3,
            3
        )

        // Outer '{' is unclosed (UNEXPECTED_LEVEL) and keeps incrementing depth so the two remaining '}' shift from (1, 0) -> (2, 1)
        assertEquals(
            listOf(
                ColorizedBracket(0, 0, 0, 1, BracketsProvider.UNEXPECTED_LEVEL),
                ColorizedBracket(1, 0, 1, 1, 1),
                ColorizedBracket(2, 0, 2, 1, 2),
                ColorizedBracket(4, 0, 4, 1, 2),
                ColorizedBracket(5, 0, 5, 1, 1)
            ),
            collectAll(provider, content)
        )

        // Append '}' at EOF: unclosed outer PairNode must NOT be reused, and all 6 braces recover
        content.insert(5, 1, "\n}")
        provider.update(
            content,
            buildPlainSpans(content),
            content.documentVersion,
            IntPair.pack(5, 1),
            IntPair.pack(5, 1),
            IntPair.pack(6, 1),
            5,
            6
        )

        assertEquals(
            listOf(
                ColorizedBracket(0, 0, 0, 1, 0),
                ColorizedBracket(1, 0, 1, 1, 1),
                ColorizedBracket(2, 0, 2, 1, 2),
                ColorizedBracket(4, 0, 4, 1, 2),
                ColorizedBracket(5, 0, 5, 1, 1),
                ColorizedBracket(6, 0, 6, 1, 0)
            ),
            collectAll(provider, content)
        )
    }

    @Test
    fun `unexpected closing bracket is reported with UNEXPECTED_LEVEL`() {
        val content = Content("{ { } } }")
        val provider = TextMateBracketsProvider(defaultConfig())
        fullUpdate(provider, content)

        assertEquals(
            listOf(
                ColorizedBracket(0, 0, 0, 1, 0),
                ColorizedBracket(0, 2, 0, 3, 1),
                ColorizedBracket(0, 4, 0, 5, 1),
                ColorizedBracket(0, 6, 0, 7, 0),
                ColorizedBracket(0, 8, 0, 9, BracketsProvider.UNEXPECTED_LEVEL)
            ),
            collectAll(provider, content)
        )
    }
}
