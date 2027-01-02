/*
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
 *
 *     Please contact Rosemoe by email 2073412493@qq.com if you need
 *     additional information or have any questions
 */
package io.github.rosemoe.sora.langs.textmate

import android.content.res.AssetManager
import dev.textmate.regex.MatchResult
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.IThemeSource
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import java.util.Locale

data class Snapshot(val rendered: String, val structural: String)

object TextMateSnapshot {

    val themes = listOf("quietlight", "darcula", "ayu-dark", "solarized_dark")

    fun prepare(assets: AssetManager): ThemeRegistry {
        FileProviderRegistry.getInstance().addFileProvider(AssetsFileResolver(assets))

        val themeRegistry = ThemeRegistry.getInstance()
        for (name in themes) {
            if (themeRegistry.findThemeByFileName(name) == null) {
                val path = "textmate/$name.json"
                val input = checkNotNull(FileProviderRegistry.getInstance().tryGetInputStream(path))
                themeRegistry.loadTheme(
                    ThemeModel(IThemeSource.fromInputStream(input, path, null), name).apply {
                        isDark = name != "quietlight"
                    }
                )
            }
        }
        val grammarRegistry = GrammarRegistry.getInstance()
        if (grammarRegistry.findGrammar("source.java") == null) {
            grammarRegistry.loadGrammars("textmate/languages.json")
        }
        return themeRegistry
    }

    fun capture(themeRegistry: ThemeRegistry): Snapshot {
        themeRegistry.setTheme(themes.first())
        val colorScheme = TextMateColorScheme.create(themeRegistry)
        val rendered = StringBuilder()
        val structural = StringBuilder()
        for (theme in themes) {
            check(themeRegistry.setTheme(theme))
            rendered.append("THEME ").append(theme).append('\n')
            structural.append("THEME ").append(theme).append('\n')
            appendEditorColors(rendered, colorScheme)
            appendEditorColors(structural, colorScheme)

            for (snippet in TextMateRegressionCorpus.snippets) {
                rendered.append("SNIPPET ").append(theme).append('/').append(snippet.name).append('\n')
                structural.append("SNIPPET ").append(theme).append('/').append(snippet.name).append('\n')
                val content = Content(snippet.code)
                val language = TextMateLanguage.create(snippet.scope, false)
                val analyzer = language.analyzeManager as TextMateAnalyzer
                try {
                    var state: MyState? = null
                    for (lineIndex in 0 until content.lineCount) {
                        val line = content.getLine(lineIndex)
                        val lineText = line.toString()
                        val result = analyzer.tokenizeLine(line, state, lineIndex)
                        state = result.state
                        rendered.append(lineIndex)
                            .append(' ')
                            .append(lineText.length)
                            .append(' ')
                            .append(foldingKind(state.foldingCache))
                            .append(' ')
                            .append(encodeSpans(lineText.length, result.spans, colorScheme))
                            .append('\n')
                        structural.append(lineIndex)
                            .append(' ')
                            .append(lineText.length)
                            .append(' ')
                            .append(foldingKind(state.foldingCache))
                            .append(' ')
                            .append(state.indent)
                            .append(' ')
                            .append(encodeTokenTypes(lineText.length, result.spans))
                            .append('\n')
                    }
                } finally {
                    analyzer.destroy()
                }
            }
        }
        return Snapshot(rendered.toString(), structural.toString())
    }

    private fun appendEditorColors(out: StringBuilder, scheme: EditorColorScheme) {
        val ids = listOf(
            "whole" to EditorColorScheme.WHOLE_BACKGROUND,
            "text" to EditorColorScheme.TEXT_NORMAL,
            "selected" to EditorColorScheme.SELECTED_TEXT_BACKGROUND,
            "lineNumber" to EditorColorScheme.LINE_NUMBER,
            "currentLine" to EditorColorScheme.CURRENT_LINE,
            "underline" to EditorColorScheme.UNDERLINE,
            "divider" to EditorColorScheme.LINE_DIVIDER,
        )
        out.append("COLORS")
        for ((name, id) in ids) {
            out.append(' ')
                .append(name)
                .append('=')
                .append(hex(scheme.getColor(id)))
        }
        out.append('\n')
    }

    private fun encodeTokenTypes(length: Int, spans: List<Span>): String {
        if (length == 0) return "0"
        val extras = IntArray(length)
        for ((index, span) in spans.withIndex()) {
            val start = span.column.coerceIn(0, length)
            val next = if (index + 1 < spans.size) spans[index + 1].column else length
            val end = next.coerceIn(start, length)
            if (start == end) continue
            val extra = span.extra as? Int ?: -1
            for (position in start until end) {
                extras[position] = extra
            }
        }
        val result = StringBuilder()
        var i = 0
        while (i < length) {
            var j = i + 1
            while (j < length && extras[j] == extras[i]) j++
            if (result.isNotEmpty()) result.append('|')
            result.append(j - i).append(':').append(extras[i])
            i = j
        }
        return result.toString()
    }

    private fun encodeSpans(length: Int, spans: List<Span>, scheme: EditorColorScheme): String {
        if (length == 0) return "0"
        val descriptors = Array(length) { "" }
        for ((index, span) in spans.withIndex()) {
            val start = span.column.coerceIn(0, length)
            val next = if (index + 1 < spans.size) spans[index + 1].column else length
            val end = next.coerceIn(start, length)
            if (start == end) continue
            val descriptor = describe(span, scheme)
            for (position in start until end) {
                descriptors[position] = descriptor
            }
        }
        val result = StringBuilder()
        var i = 0
        while (i < length) {
            val d = descriptors[i]
            var j = i + 1
            while (j < length && descriptors[j] == d) j++
            if (result.isNotEmpty()) result.append('|')
            result.append(j - i).append(':').append(d)
            i = j
        }
        return result.toString()
    }

    private fun describe(span: Span, scheme: EditorColorScheme): String {
        val style = span.style
        val fg = scheme.getColor(span.foregroundColorId)
        val bgId = span.backgroundColorId
        val bg = if (bgId == 0) -1 else scheme.getColor(bgId)
        var flags = 0
        if (TextStyle.isBold(style)) flags = flags or 1
        if (TextStyle.isItalics(style)) flags = flags or 2
        if (TextStyle.isStrikeThrough(style)) flags = flags or 4
        if (TextStyle.isNoCompletion(style)) flags = flags or 8
        val extra = span.extra as? Int ?: -1
        val underline = span.underlineColor?.resolve(scheme) ?: -1
        return String.format(
            Locale.ROOT,
            "%s/%s/%d/%d/%s",
            hex(fg),
            hex(bg),
            flags,
            extra,
            hex(underline)
        )
    }

    private fun foldingKind(foldingCache: MatchResult?): String {
        if (foldingCache == null) return "-"
        val indices = foldingCache.captureIndices
        return if (indices.size > 1 && indices[1].length > 0) "S" else "E"
    }

    private fun hex(color: Int): String = String.format(Locale.ROOT, "%08x", color)
}
