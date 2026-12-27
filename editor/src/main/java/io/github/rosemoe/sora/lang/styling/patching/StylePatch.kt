/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 */
package io.github.rosemoe.sora.lang.styling.patching

import io.github.rosemoe.sora.lang.styling.color.ResolvableColor
import io.github.rosemoe.sora.lang.styling.span.SpanExternalRenderer
import io.github.rosemoe.sora.lang.styling.util.RangeAnchoredObject

/**
 * Range-anchored style overrides merged on top of language [io.github.rosemoe.sora.lang.styling.Span]s.
 */
class StylePatch @JvmOverloads constructor(
    override var startLine: Int,
    override var startColumn: Int,
    override var endLine: Int,
    override var endColumn: Int,
    var overrideForeground: ResolvableColor? = null,
    var overrideBackground: ResolvableColor? = null,
    var overrideItalics: Boolean? = null,
    var overrideBold: Boolean? = null,
    var overrideStrikeThrough: Boolean? = null,
    var overrideUnderlineColor: ResolvableColor? = null,
    var externalRenderer: SpanExternalRenderer? = null
) : RangeAnchoredObject {

    fun copy() = StylePatch(
        startLine, startColumn, endLine, endColumn,
        overrideForeground, overrideBackground, overrideItalics, overrideBold,
        overrideStrikeThrough, overrideUnderlineColor, externalRenderer
    )
}
