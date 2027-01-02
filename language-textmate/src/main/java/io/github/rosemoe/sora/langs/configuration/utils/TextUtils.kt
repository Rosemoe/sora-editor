/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 *
 *    Portions of this file are based on Microsoft VS Code's text utilities
 *    (https://github.com/microsoft/vscode/tree/1.151.1),
 *    Copyright (c) Microsoft Corporation, licensed under the MIT License.
 */
package io.github.rosemoe.sora.langs.configuration.utils

import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.util.IntPair
import io.github.rosemoe.sora.text.TextUtils as SoraTextUtils

/**
 * Text utilities used by language configuration/indentation integration.
 */
object TextUtils {

    @JvmStatic
    fun normalizeIndentation(text: String, tabSize: Int, insertSpaces: Boolean): String {
        var firstNonWhitespaceIndex = firstNonWhitespaceIndex(text)
        if (firstNonWhitespaceIndex == -1) {
            firstNonWhitespaceIndex = text.length
        }
        return normalizeIndentationFromWhitespace(
            text.substring(0, firstNonWhitespaceIndex),
            tabSize,
            insertSpaces
        ) + text.substring(firstNonWhitespaceIndex)
    }

    private fun normalizeIndentationFromWhitespace(
        text: String,
        tabSize: Int,
        insertSpaces: Boolean,
    ): String {
        var spacesCnt = 0
        for (ch in text) {
            if (ch == '\t') {
                spacesCnt += tabSize
            } else {
                spacesCnt++
            }
        }

        val result = StringBuilder()
        if (!insertSpaces) {
            val tabsCnt = spacesCnt / tabSize
            spacesCnt %= tabSize
            repeat(tabsCnt) { result.append('\t') }
        }

        repeat(spacesCnt) { result.append(' ') }
        return result.toString()
    }

    /**
     * Returns the start of [string] at [offset] in [text], or `-1` if it is not found nearby.
     */
    @JvmStatic
    fun startIndexOfOffsetTouchingString(text: String, offset: Int, string: String): Int {
        var start = offset - string.length
        start = if (start < 0) 0 else start
        var end = offset + string.length
        end = if (end >= text.length) text.length else end
        return try {
            val indexInSubtext = text.substring(start, end).indexOf(string)
            if (indexInSubtext == -1) -1 else start + indexInSubtext
        } catch (_: IndexOutOfBoundsException) {
            -1
        }
    }

    private fun firstNonWhitespaceIndex(text: String): Int {
        for (i in text.indices) {
            val c = text[i]
            if (c != ' ' && c != '\t') {
                return i
            }
        }
        return -1
    }

    @JvmStatic
    fun getIndentationFromWhitespace(whitespace: String, tabSize: Int, insertSpaces: Boolean): String {
        val tab = "\t"
        var indentOffset = 0
        var startsWithTab: Boolean
        var startsWithSpaces: Boolean
        val spaces = if (insertSpaces) " ".repeat(tabSize) else ""
        do {
            startsWithTab = whitespace.startsWith(tab, indentOffset)
            startsWithSpaces = insertSpaces && whitespace.startsWith(spaces, indentOffset)
            if (startsWithTab) {
                indentOffset += tab.length
            }
            if (startsWithSpaces) {
                indentOffset += spaces.length
            }
        } while (startsWithTab || startsWithSpaces)
        return whitespace.substring(0, indentOffset)
    }

    @JvmStatic
    fun getIndentationAtPosition(doc: Content, offset: Int): String {
        return try {
            val position = doc.indexer.getCharPosition(offset)
            val lineStartOffset = offset - position.column
            val indentationEndOffset = findEndOfWhiteSpace(doc, lineStartOffset, offset)
            doc.substring(lineStartOffset, indentationEndOffset)
        } catch (_: Exception) {
            ""
        }
    }

    private fun findEndOfWhiteSpace(doc: Content, startAt: Int, endAt: Int): Int {
        var offset = startAt
        while (offset < endAt) {
            val c = doc[offset]
            if (c != ' ' && c != '\t') {
                return offset
            }
            offset++
        }
        return endAt
    }

    @JvmStatic
    fun isBlankLine(doc: Content, line: Int): Boolean {
        return try {
            val lineContent = doc.getLine(line)
            for (i in 0 until lineContent.length) {
                if (!Character.isWhitespace(lineContent[i])) {
                    return false
                }
            }
            true
        } catch (_: Exception) {
            true
        }
    }

    @JvmStatic
    fun getLeadingWhitespace(str: String, start: Int, end: Int): String {
        for (i in start until end) {
            val ch = str[i]
            if (ch != ' ' && ch != '\t') {
                return str.substring(start, i)
            }
        }
        return str.substring(start, end)
    }

    @JvmStatic
    fun getLeadingWhitespace(str: String): String =
        getLeadingWhitespace(str, 0, str.length)

    @JvmStatic
    fun getLinePrefixingWhitespaceAtPosition(d: Content, position: CharPosition): String {
        val line = d.getLine(position.line)
        val startIndex = IntPair.getFirst(
            SoraTextUtils.findLeadingAndTrailingWhitespacePos(line)
        )
        return line.subSequence(0, startIndex).toString()
    }
}
