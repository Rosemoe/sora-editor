/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 */
package io.github.rosemoe.sora.lang.styling.patching

import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.lang.styling.SpanFactory
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.lang.styling.span.SpanColorResolver
import io.github.rosemoe.sora.lang.styling.span.SpanExtAttrs
import io.github.rosemoe.sora.lang.styling.span.SpanExternalRenderer
import io.github.rosemoe.sora.lang.styling.util.RangeAnchoredContainer

class StylePatchesContainer @JvmOverloads constructor(
    copyOnAdd: Boolean = false
) : RangeAnchoredContainer<StylePatch>(copyOnAdd) {

    override fun copyItem(item: StylePatch): StylePatch = item.copy()

    fun applyToSpans(line: Int, lineLength: Int, base: List<Span>): List<Span> {
        val patches = getForLine(line)
        if (patches.isEmpty() || base.isEmpty()) return base
        var prevEnd = -1
        for (patch in patches) {
            val start = if (patch.startLine < line) 0 else patch.startColumn.coerceIn(0, lineLength)
            val end = if (patch.endLine > line) lineLength else patch.endColumn.coerceIn(0, lineLength)
            if (start >= end) continue
            if (start < prevEnd) return overlayPatches(line, lineLength, base, patches)
            prevEnd = end
        }
        return sweepPatches(line, lineLength, base, patches)
    }

    private fun sweepPatches(
        line: Int, lineLength: Int, base: List<Span>, patches: List<StylePatch>
    ): List<Span> {
        val result = ArrayList<Span>(base.size)
        var patchIndex = 0
        for (i in base.indices) {
            val span = base[i]
            val spanStart = span.column
            val spanEnd = if (i + 1 < base.size) base[i + 1].column else lineLength
            var cursor = spanStart
            var changed = false
            while (patchIndex < patches.size) {
                val patch = patches[patchIndex]
                val pStart = if (patch.startLine < line) 0 else patch.startColumn.coerceIn(0, lineLength)
                val pEnd = if (patch.endLine > line) lineLength else patch.endColumn.coerceIn(0, lineLength)
                if (pEnd <= spanStart) {
                    patchIndex++
                    continue
                }
                if (pStart >= spanEnd) break
                if (cursor < pStart) result.add(spanOf(span, cursor, null))
                val oStart = maxOf(cursor, pStart)
                val oEnd = minOf(spanEnd, pEnd)
                if (oStart < oEnd) {
                    result.add(spanOf(span, oStart, patch))
                    cursor = oEnd
                    changed = true
                }
                if (pEnd <= spanEnd) patchIndex++ else break
            }
            if (!changed) {
                result.add(span)
            } else if (cursor < spanEnd) {
                result.add(spanOf(span, cursor, null))
            }
        }
        return result
    }

    private fun overlayPatches(
        line: Int, lineLength: Int, base: List<Span>, patches: List<StylePatch>
    ): List<Span> {
        var current = base
        for (patch in patches) {
            val start = if (patch.startLine < line) 0 else patch.startColumn.coerceIn(0, lineLength)
            val end = if (patch.endLine > line) lineLength else patch.endColumn.coerceIn(0, lineLength)
            if (start >= end) continue
            val next = ArrayList<Span>(current.size + 2)
            for (i in current.indices) {
                val span = current[i]
                val spanStart = span.column
                val spanEnd = if (i + 1 < current.size) current[i + 1].column else lineLength
                if (spanEnd <= start || spanStart >= end) {
                    next.add(span)
                } else {
                    if (spanStart < start) next.add(spanOf(span, spanStart, null))
                    val oStart = maxOf(spanStart, start)
                    val oEnd = minOf(spanEnd, end)
                    next.add(spanOf(span, oStart, patch))
                    if (oEnd < spanEnd) next.add(spanOf(span, oEnd, null))
                }
            }
            current = next
        }
        return current
    }

    private fun spanOf(span: Span, column: Int, patch: StylePatch?): Span {
        var style = span.style
        patch?.overrideBold?.let {
            style = if (it) style or TextStyle.BOLD_BIT else style and TextStyle.BOLD_BIT.inv()
        }
        patch?.overrideItalics?.let {
            style = if (it) style or TextStyle.ITALICS_BIT else style and TextStyle.ITALICS_BIT.inv()
        }
        patch?.overrideStrikeThrough?.let {
            style = if (it) style or TextStyle.STRIKETHROUGH_BIT else style and TextStyle.STRIKETHROUGH_BIT.inv()
        }
        val needsExt = patch != null && (
            patch.overrideForeground != null ||
            patch.overrideBackground != null ||
            patch.overrideUnderlineColor != null ||
            patch.externalRenderer != null
        )
        if (!needsExt) {
            return span.copy().also {
                it.column = column
                it.style = style
            }
        }
        val result = SpanFactory.obtain(column, style)
        result.extra = span.extra
        result.underlineColor = patch!!.overrideUnderlineColor ?: span.underlineColor
        val prevColors = span.getSpanExt<SpanColorResolver>(SpanExtAttrs.EXT_COLOR_RESOLVER)
        if (patch.overrideForeground != null || patch.overrideBackground != null) {
            result.setSpanExt(SpanExtAttrs.EXT_COLOR_RESOLVER, PatchColorResolver(patch, prevColors))
        } else if (prevColors != null) {
            result.setSpanExt(SpanExtAttrs.EXT_COLOR_RESOLVER, prevColors)
        }
        val renderer = patch.externalRenderer
            ?: span.getSpanExt<SpanExternalRenderer>(SpanExtAttrs.EXT_EXTERNAL_RENDERER)
        if (renderer != null) {
            result.setSpanExt(SpanExtAttrs.EXT_EXTERNAL_RENDERER, renderer)
        }
        return result
    }

    private class PatchColorResolver(
        private val patch: StylePatch,
        private val fallback: SpanColorResolver?
    ) : SpanColorResolver {
        override fun getForegroundColor(span: Span) =
            patch.overrideForeground ?: fallback?.getForegroundColor(span)

        override fun getBackgroundColor(span: Span) =
            patch.overrideBackground ?: fallback?.getBackgroundColor(span)
    }
}
