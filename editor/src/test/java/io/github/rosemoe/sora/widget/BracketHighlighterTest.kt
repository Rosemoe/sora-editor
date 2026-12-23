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
package io.github.rosemoe.sora.widget

import android.view.View
import com.google.common.truth.Truth.assertThat
import io.github.rosemoe.sora.lang.brackets.BracketsProvider
import io.github.rosemoe.sora.lang.brackets.PairedBracket
import io.github.rosemoe.sora.lang.brackets.SimpleBracketsCollector
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.lang.styling.SpanFactory
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.lang.styling.span.SpanColorResolver
import io.github.rosemoe.sora.lang.styling.span.SpanExtAttrs
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class BracketHighlighterTest {

    private class FakeBracketsProvider(
        var ready: Boolean = true,
        val pair: PairedBracket? = null,
        val colorized: List<IntArray> = emptyList()
    ) : BracketsProvider {
        override fun isReadyFor(text: Content): Boolean = ready

        override fun getPairedBracketAt(text: Content, index: Int): PairedBracket? = pair

        override fun forEachColorizedBracket(
            text: Content,
            startLine: Int,
            endLine: Int,
            consumer: BracketsProvider.BracketConsumer
        ) {
            for (b in colorized) {
                if (b[2] >= startLine && b[0] <= endLine) {
                    consumer.accept(b[0], b[1], b[2], b[3], b[4])
                }
            }
        }
    }

    private fun createLaidOutEditor(text: String): CodeEditor {
        val editor = CodeEditor(RuntimeEnvironment.getApplication())
        editor.setText(text)
        editor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        )
        editor.layout(0, 0, 1080, 1920)
        return editor
    }

    @Test
    fun `SimpleBracketsCollector getPairedBracketAt returns ordered left and right indices`() {
        val text = Content("01(4567890)")
        val collector = SimpleBracketsCollector()
        collector.add(2, 10)
        val atOpen = collector.getPairedBracketAt(text, 2)
        assertThat(atOpen).isNotNull()
        assertThat(atOpen!!.leftIndex).isEqualTo(2)
        assertThat(atOpen.rightIndex).isEqualTo(10)

        val atClose = collector.getPairedBracketAt(text, 10)
        assertThat(atClose).isNotNull()
        assertThat(atClose!!.leftIndex).isEqualTo(2)
        assertThat(atClose.rightIndex).isEqualTo(10)
    }

    @Test
    fun `rainbow patches and matched pair patches and highlights work together`() {
        val editor = createLaidOutEditor("foo((x))")
        editor.colorScheme.setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_FOREGROUND, 0xFFFF0000.toInt())
        editor.colorScheme.setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BACKGROUND, 0x3300FF00)
        editor.colorScheme.setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_UNDERLINE, 0xFF0000FF.toInt())
        editor.props.boldMatchingDelimiters = true
        editor.isBracketPairColorizationEnabled = true
        editor.setSelection(0, 3)

        val provider = FakeBracketsProvider(
            pair = PairedBracket(3, 1, 7, 1, 0),
            colorized = listOf(
                intArrayOf(0, 3, 0, 4, 0),
                intArrayOf(0, 4, 0, 5, 1),
                intArrayOf(0, 6, 0, 7, 1),
                intArrayOf(0, 7, 0, 8, 0)
            )
        )
        editor.styleDelegate.updateBracketProvider(editor.editorLanguage.analyzeManager, provider)
        ShadowLooper.idleMainLooper()

        val baseSpans = listOf(SpanFactory.obtainNoExt(0, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)))
        val patched = editor.styleDelegate.applyBracketPatches(editor, 0, 8, baseSpans)

        fun resolvedFg(span: Span): Int? =
            span.getSpanExt<SpanColorResolver>(SpanExtAttrs.EXT_COLOR_RESOLVER)
                ?.getForegroundColor(span)
                ?.resolve(editor.colorScheme)

        // col 3 '(' gets matched FG + bold + underline
        val openOuter = patched.first { it.column == 3 }
        assertThat(resolvedFg(openOuter)).isEqualTo(0xFFFF0000.toInt())
        assertThat(TextStyle.isBold(openOuter.style)).isTrue()
        assertThat(openOuter.underlineColor).isNotNull()

        // col 4 '(' gets rainbow level 1 (BRACKET_HIGHLIGHTING_FOREGROUND_2)
        val openInner = patched.first { it.column == 4 }
        assertThat(resolvedFg(openInner))
            .isEqualTo(editor.colorScheme.getColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_2))

        // col 7 ')' gets matched FG
        val closeOuter = patched.first { it.column == 7 }
        assertThat(resolvedFg(closeOuter)).isEqualTo(0xFFFF0000.toInt())

        // Matched highlights container has 2 regions (outer '(' and ')')
        val highlights = editor.styleDelegate.getMatchedBracketHighlights(editor)
        assertThat(highlights).isNotNull()
        assertThat(highlights!!.getForLine(0)).hasSize(2)

        // Selecting text hides matched pair highlights
        editor.setSelectionRegion(0, 3, 0, 5)
        ShadowLooper.idleMainLooper()
        assertThat(editor.styleDelegate.getMatchedBracketHighlights(editor)).isNull()
    }

    @Test
    fun `adjacent matched brackets merge into a single highlight region`() {
        val editor = createLaidOutEditor("()")
        editor.colorScheme.setColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BACKGROUND, 0x3300FF00)
        editor.setSelection(0, 1)

        val provider = FakeBracketsProvider(pair = PairedBracket(0, 1, 1, 1, 0))
        editor.styleDelegate.updateBracketProvider(editor.editorLanguage.analyzeManager, provider)
        ShadowLooper.idleMainLooper()

        val highlights = editor.styleDelegate.getMatchedBracketHighlights(editor)
        assertThat(highlights).isNotNull()
        val lineHighlights = highlights!!.getForLine(0)
        assertThat(lineHighlights).hasSize(1)
        assertThat(lineHighlights[0].startColumn).isEqualTo(0)
        assertThat(lineHighlights[0].endColumn).isEqualTo(2)
    }

    @Test
    fun `unexpected bracket level uses BRACKET_HIGHLIGHTING_UNEXPECTED_FOREGROUND`() {
        val editor = createLaidOutEditor("{{}")
        editor.isBracketPairColorizationEnabled = true

        val provider = FakeBracketsProvider(
            colorized = listOf(
                intArrayOf(0, 0, 0, 1, BracketsProvider.UNEXPECTED_LEVEL),
                intArrayOf(0, 1, 0, 2, 1),
                intArrayOf(0, 2, 0, 3, 1)
            )
        )
        editor.styleDelegate.updateBracketProvider(editor.editorLanguage.analyzeManager, provider)
        ShadowLooper.idleMainLooper()

        val baseSpans = listOf(SpanFactory.obtainNoExt(0, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)))
        val patched = editor.styleDelegate.applyBracketPatches(editor, 0, 3, baseSpans)

        fun resolvedFg(span: Span): Int? =
            span.getSpanExt<SpanColorResolver>(SpanExtAttrs.EXT_COLOR_RESOLVER)
                ?.getForegroundColor(span)
                ?.resolve(editor.colorScheme)

        assertThat(resolvedFg(patched.first { it.column == 0 }))
            .isEqualTo(editor.colorScheme.getColor(EditorColorScheme.BRACKET_HIGHLIGHTING_UNEXPECTED_FOREGROUND))
        assertThat(resolvedFg(patched.first { it.column == 1 }))
            .isEqualTo(editor.colorScheme.getColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_2))
        assertThat(resolvedFg(patched.first { it.column == 2 }))
            .isEqualTo(editor.colorScheme.getColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_2))
    }
}
