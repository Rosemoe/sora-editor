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

import androidx.collection.MutableIntSet
import io.github.rosemoe.sora.lang.brackets.BracketsProvider
import io.github.rosemoe.sora.lang.brackets.PairedBracket
import io.github.rosemoe.sora.lang.styling.HighlightTextContainer
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.lang.styling.color.EditorColor
import io.github.rosemoe.sora.lang.styling.patching.StylePatch
import io.github.rosemoe.sora.lang.styling.patching.StylePatchesContainer
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.lang.styling.inlayHint.IntSetUpdateRange
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

internal class BracketHighlighter {

    private class RainbowWindow(
        val provider: BracketsProvider,
        val version: Long,
        val startLine: Int,
        val endLine: Int,
        var patches: StylePatchesContainer?,
        val lineHashes: LongArray,
        val extraLines: MutableIntSet = MutableIntSet()
    ) {
        fun hashFor(line: Int): Long =
            if (line in startLine..endLine) lineHashes[line - startLine] else Long.MIN_VALUE
    }

    var provider: BracketsProvider? = null
        private set

    var colorizationEnabled: Boolean = false
        private set

    private var rainbow: RainbowWindow? = null
    private var rainbowStale: Boolean = false

    private var matchedPair: PairedBracket? = null
    private var matchedBold: Boolean = false
    private var matchedPatches: StylePatchesContainer? = null
    private var matchedHighlights: HighlightTextContainer? = null

    fun setColorizationEnabled(editor: CodeEditor?, enabled: Boolean) {
        if (colorizationEnabled == enabled) return
        colorizationEnabled = enabled
        rainbow = null
        rainbowStale = false
        if (editor != null && !editor.isReleased) {
            editor.renderContext.invalidateRenderNodes()
            editor.renderer.updateTimestamp()
            editor.invalidate()
        }
    }

    fun onProviderChanged(editor: CodeEditor, newProvider: BracketsProvider?) {
        provider = newProvider
        updateMatchedPair(editor, force = false)
        if (colorizationEnabled) {
            if (newProvider == null) {
                invalidateRainbow(editor)
            } else {
                rainbowStale = true
                refreshRainbowDiff(editor)
            }
        }
    }

    fun onColorSchemeChanged(editor: CodeEditor) {
        if (colorizationEnabled) {
            invalidateRainbow(editor)
        }
        updateMatchedPair(editor, force = true)
    }

    fun onStylesUpdated(editor: CodeEditor, invalidateAllNodes: Boolean) {
        updateMatchedPair(editor, force = false)
        if (colorizationEnabled && provider != null) {
            if (invalidateAllNodes) {
                refreshRainbowDiff(editor)
            } else {
                rainbowStale = true
            }
        }
    }

    fun onEdit(isInsert: Boolean, startLine: Int, startCol: Int, endLine: Int, endCol: Int) {
        val shiftPatches = { c: StylePatchesContainer? ->
            if (isInsert) c?.updateOnInsertion(startLine, startCol, endLine, endCol)
            else c?.updateOnDeletion(startLine, startCol, endLine, endCol)
        }
        shiftPatches(rainbow?.patches)
        rainbow?.extraLines?.clear()
        shiftPatches(matchedPatches)
        if (isInsert) {
            matchedHighlights?.updateOnInsertion(startLine, startCol, endLine, endCol)
        } else {
            matchedHighlights?.updateOnDeletion(startLine, startCol, endLine, endCol)
        }
        matchedPair = null
    }

    fun reset() {
        provider = null
        rainbow = null
        rainbowStale = false
        matchedPair = null
        matchedPatches = null
        matchedHighlights = null
    }

    fun applySpans(editor: CodeEditor, line: Int, lineLength: Int, spans: List<Span>): List<Span> {
        if (spans.isEmpty()) return spans
        var result = applyRainbow(editor, line, lineLength, spans)
        if (canShowMatchedPair(editor)) {
            if (matchedPatches != null && matchedBold != editor.props.boldMatchingDelimiters) {
                updateMatchedPair(editor, force = true)
            }
            val matched = matchedPatches
            if (matched != null && !matched.isEmpty()) {
                result = matched.applyToSpans(line, lineLength, result)
            }
        }
        return result
    }

    fun matchedHighlights(editor: CodeEditor): HighlightTextContainer? {
        val highlights = matchedHighlights
        return if (highlights != null && !highlights.isEmpty() && canShowMatchedPair(editor)) highlights else null
    }

    fun updateMatchedPair(editor: CodeEditor, force: Boolean) {
        if (editor.isReleased) return
        val text = editor.text ?: return
        val p = provider
        val pair = if (p != null && canShowMatchedPair(editor)) {
            p.getPairedBracketAt(text, editor.cursor.left)?.takeIf {
                isValidRange(text, it.leftIndex, it.leftLength) &&
                    isValidRange(text, it.rightIndex, it.rightLength)
            }
        } else {
            null
        }
        val bold = editor.props.boldMatchingDelimiters
        if (!force && samePair(matchedPair, pair) && (pair == null || matchedBold == bold)) {
            return
        }

        val affected = MutableIntSet()
        matchedPatches?.let { affected.addAll(it.getLineNumbers()) }
        matchedHighlights?.let { affected.addAll(it.getLineNumbers()) }

        matchedPair = pair
        matchedBold = bold
        if (pair == null) {
            matchedPatches = null
            matchedHighlights = null
        } else {
            val scheme = editor.colorScheme
            val hasFg = scheme.getColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_FOREGROUND) != 0
            val hasUl = scheme.getColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_UNDERLINE) != 0
            val hasBg = scheme.getColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BACKGROUND) != 0
            val hasBorder = scheme.getColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BORDER) != 0

            val patches = if (hasFg || hasUl || bold) StylePatchesContainer(false) else null
            val highlights = if (hasBg || hasBorder) HighlightTextContainer(false) else null

            if (pair.leftIndex + pair.leftLength == pair.rightIndex) {
                addMatchedRange(text, pair.leftIndex, pair.rightIndex + pair.rightLength, hasFg, hasUl, bold, patches, highlights)
            } else {
                addMatchedRange(text, pair.leftIndex, pair.leftIndex + pair.leftLength, hasFg, hasUl, bold, patches, highlights)
                addMatchedRange(text, pair.rightIndex, pair.rightIndex + pair.rightLength, hasFg, hasUl, bold, patches, highlights)
            }

            matchedPatches = patches?.takeIf { !it.isEmpty() }
            matchedHighlights = highlights?.takeIf { !it.isEmpty() }
            matchedPatches?.let { affected.addAll(it.getLineNumbers()) }
            matchedHighlights?.let { affected.addAll(it.getLineNumbers()) }
        }

        if (!affected.isEmpty()) {
            editor.renderContext.updateForRange(IntSetUpdateRange(affected))
            editor.renderer.updateTimestamp()
            editor.invalidate()
        }
    }

    private fun applyRainbow(editor: CodeEditor, line: Int, lineLength: Int, spans: List<Span>): List<Span> {
        val p = provider
        if (!colorizationEnabled || p == null) return spans
        val text = editor.text
        val lineCount = text.lineCount
        if (line !in 0 until lineCount) return spans

        val version = text.documentVersion
        var win = rainbow
        if (win == null || rainbowStale || win.provider !== p || win.version != version) {
            if (!p.isReadyFor(text)) {
                val prev = win?.patches
                return if (prev != null && !prev.isEmpty()) prev.applyToSpans(line, lineLength, spans) else spans
            }
            win = rebuildRainbow(editor, p, text, version, line, lineCount)
        } else if (line < win.startLine || line > win.endLine) {
            val firstVis = editor.firstVisibleLine.coerceIn(0, lineCount - 1)
            val lastVis = editor.lastVisibleLine.coerceIn(firstVis, lineCount - 1)
            if (line in firstVis..lastVis) {
                win = rebuildRainbow(editor, p, text, version, line, lineCount)
            } else if (win.extraLines.add(line)) {
                val colors = activeColors(editor.colorScheme)
                val unexpectedColor = unexpectedColor(editor.colorScheme)
                if (colors.isNotEmpty() || unexpectedColor != null) {
                    val target = win.patches ?: StylePatchesContainer(false).also { win.patches = it }
                    collectRainbow(p, text, line, line, colors, unexpectedColor, target, null, 0)
                }
            }
        }
        val patches = win.patches
        return if (patches != null && !patches.isEmpty()) patches.applyToSpans(line, lineLength, spans) else spans
    }

    private fun refreshRainbowDiff(editor: CodeEditor) {
        if (editor.isReleased) return
        val p = provider ?: return
        val text = editor.text ?: return
        val lineCount = text.lineCount
        if (lineCount == 0) return
        val version = text.documentVersion
        val prev = rainbow
        if (prev != null && !rainbowStale && prev.provider === p && prev.version == version) {
            return
        }
        if (!p.isReadyFor(text)) {
            rainbowStale = true
            return
        }
        val firstVis = editor.firstVisibleLine.coerceIn(0, lineCount - 1)
        val lastVis = editor.lastVisibleLine.coerceIn(firstVis, lineCount - 1)
        val next = rebuildRainbow(editor, p, text, version, firstVis, lineCount)
        if (prev == null) {
            editor.renderContext.invalidateRenderNodes()
            editor.renderer.updateTimestamp()
            editor.invalidate()
            return
        }
        val changed = MutableIntSet()
        for (line in firstVis..lastVis) {
            if (prev.hashFor(line) != next.hashFor(line)) {
                changed.add(line)
            }
        }
        if (!changed.isEmpty()) {
            editor.renderContext.updateForRange(IntSetUpdateRange(changed))
            editor.renderer.updateTimestamp()
            editor.invalidate()
        }
    }

    private fun rebuildRainbow(
        editor: CodeEditor,
        p: BracketsProvider,
        text: Content,
        version: Long,
        line: Int,
        lineCount: Int
    ): RainbowWindow {
        val firstVis = editor.firstVisibleLine.coerceIn(0, lineCount - 1)
        val lastVis = editor.lastVisibleLine.coerceIn(firstVis, lineCount - 1)
        val anchorStart = if (line in firstVis..lastVis) firstVis else line
        val anchorEnd = if (line in firstVis..lastVis) lastVis else line
        val startLine = (anchorStart - WINDOW_PADDING).coerceAtLeast(0)
        val endLine = (anchorEnd + WINDOW_PADDING).coerceAtMost(lineCount - 1)
        val hashes = LongArray(endLine - startLine + 1)
        val colors = activeColors(editor.colorScheme)
        val unexpectedColor = unexpectedColor(editor.colorScheme)
        val patches = if (colors.isNotEmpty() || unexpectedColor != null) {
            StylePatchesContainer(false).also {
                collectRainbow(p, text, startLine, endLine, colors, unexpectedColor, it, hashes, startLine)
            }.takeIf { !it.isEmpty() }
        } else {
            null
        }
        rainbowStale = false
        return RainbowWindow(p, version, startLine, endLine, patches, hashes).also { rainbow = it }
    }

    private fun collectRainbow(
        p: BracketsProvider,
        text: Content,
        startLine: Int,
        endLine: Int,
        colors: List<EditorColor>,
        unexpectedColor: EditorColor?,
        target: StylePatchesContainer,
        hashes: LongArray?,
        hashBaseLine: Int
    ) {
        val count = colors.size
        p.forEachColorizedBracket(text, startLine, endLine) { sLine, sCol, eLine, eCol, level ->
            val color = when {
                level >= 0 && count > 0 -> colors[Math.floorMod(level, count)]
                level == BracketsProvider.UNEXPECTED_LEVEL -> unexpectedColor
                else -> null
            }
            if (color != null) {
                target.add(StylePatch(sLine, sCol, eLine, eCol, overrideForeground = color))
                if (hashes != null) {
                    val tokenHash = ((sCol.toLong() shl 32) xor (eCol.toLong() shl 16) xor (level.toLong() + 31L))
                    val from = maxOf(sLine, hashBaseLine)
                    val to = minOf(eLine, hashBaseLine + hashes.size - 1)
                    for (l in from..to) {
                        val idx = l - hashBaseLine
                        hashes[idx] = hashes[idx] * 31L + tokenHash
                    }
                }
            }
        }
    }

    private fun invalidateRainbow(editor: CodeEditor) {
        rainbowStale = true
        if (!editor.isReleased) {
            editor.renderContext.invalidateRenderNodes()
            editor.renderer.updateTimestamp()
            editor.invalidate()
        }
    }

    private fun canShowMatchedPair(editor: CodeEditor): Boolean =
        editor.isHighlightBracketPair &&
            editor.props.highlightMatchingDelimiters &&
            editor.text != null &&
            !editor.cursor.isSelected &&
            editor.inputConnection?.composingText?.isComposing != true

    private companion object {
        const val WINDOW_PADDING = 48

        val MATCHED_FG = EditorColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_FOREGROUND)
        val MATCHED_UL = EditorColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_UNDERLINE)
        val MATCHED_BG = EditorColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BACKGROUND)
        val MATCHED_BORDER = EditorColor(EditorColorScheme.HIGHLIGHTED_DELIMITERS_BORDER)

        val RAINBOW_COLORS = arrayOf(
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_1),
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_2),
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_3),
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_4),
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_5),
            EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_6)
        )
        val UNEXPECTED_COLOR = EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_UNEXPECTED_FOREGROUND)

        fun activeColors(scheme: EditorColorScheme): List<EditorColor> =
            RAINBOW_COLORS.filter { it.resolve(scheme) != 0 }

        fun unexpectedColor(scheme: EditorColorScheme): EditorColor? =
            UNEXPECTED_COLOR.takeIf { it.resolve(scheme) != 0 }

        fun isValidRange(text: Content, index: Int, length: Int): Boolean =
            index >= 0 && length > 0 && index + length <= text.length

        fun samePair(a: PairedBracket?, b: PairedBracket?): Boolean =
            if (a == null || b == null) a === b
            else a.leftIndex == b.leftIndex && a.leftLength == b.leftLength &&
                a.rightIndex == b.rightIndex && a.rightLength == b.rightLength

        fun addMatchedRange(
            text: Content,
            startIndex: Int,
            endIndex: Int,
            hasFg: Boolean,
            hasUl: Boolean,
            bold: Boolean,
            patches: StylePatchesContainer?,
            highlights: HighlightTextContainer?
        ) {
            val indexer = text.indexer
            val start = indexer.getCharPosition(startIndex)
            val end = indexer.getCharPosition(endIndex)
            patches?.add(
                StylePatch(
                    start.line, start.column, end.line, end.column,
                    overrideForeground = if (hasFg) MATCHED_FG else null,
                    overrideBold = if (bold) true else null,
                    overrideUnderlineColor = if (hasUl) MATCHED_UL else null
                )
            )
            highlights?.add(
                HighlightTextContainer.HighlightText(
                    start.line, start.column, end.line, end.column,
                    MATCHED_BG, MATCHED_BORDER
                )
            )
        }
    }
}
