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
package io.github.rosemoe.sora.lang.styling

import android.graphics.Canvas
import android.graphics.RectF
import io.github.rosemoe.sora.graphics.Paint
import io.github.rosemoe.sora.lang.styling.color.EditorColor
import io.github.rosemoe.sora.lang.styling.color.ResolvableColor
import io.github.rosemoe.sora.lang.styling.util.RangeAnchoredContainer
import io.github.rosemoe.sora.lang.styling.util.RangeAnchoredObject
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.style.DiagnosticIndicatorStyle

fun interface HighlightTextRenderer {
    fun draw(
        canvas: Canvas,
        rect: RectF,
        textBottom: Float,
        paint: Paint,
        colorScheme: EditorColorScheme
    )
}

/**
 * Container for range-anchored text highlights and row-level overlays (backgrounds, indicator
 * underlines, or custom [HighlightTextRenderer] drawings under or over glyphs).
 */
class HighlightTextContainer @JvmOverloads constructor(
    copyOnAdd: Boolean = false
) : RangeAnchoredContainer<HighlightTextContainer.HighlightText>(copyOnAdd) {

    class HighlightText @JvmOverloads constructor(
        override var startLine: Int,
        override var startColumn: Int,
        override var endLine: Int,
        override var endColumn: Int,
        val color: ResolvableColor = EditorColor(EditorColorScheme.TEXT_HIGHLIGHT_BACKGROUND),
        val borderColor: ResolvableColor = EditorColor(EditorColorScheme.TEXT_HIGHLIGHT_BORDER),
        val overText: Boolean = false,
        val indicatorStyle: DiagnosticIndicatorStyle? = null,
        val renderer: HighlightTextRenderer? = null
    ) : RangeAnchoredObject {
        fun copy() = HighlightText(
            startLine, startColumn, endLine, endColumn,
            color, borderColor, overText, indicatorStyle, renderer
        )
    }

    override fun copyItem(item: HighlightText): HighlightText = item.copy()
}
