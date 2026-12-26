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
package io.github.rosemoe.sora.langs.textmate.onig

import dev.textmate.regex.CaptureIndex
import dev.textmate.regex.MatchResult
import dev.textmate.regex.OnigScanner
import dev.textmate.regex.OnigString
import io.github.rosemoe.oniguruma.OnigNative

internal class NativeOnigScanner(patterns: List<String>) : OnigScanner {

    private val regExps: List<NativeOnigRegExp> = patterns.map { createRegExp(it) }
    private val pointers: LongArray = LongArray(regExps.size) { regExps[it].pointer }

    override fun findNextMatchSync(string: OnigString, startPosition: Int): MatchResult? {
        val utf8Bytes = string.utf8Bytes
        val byteOffset = string.charToByteOffset(startPosition)
        try {
            // A zero cache key disables the native cache because OnigString has no stable unique key.
            val ranges = OnigNative.regexSearchBatch(
                pointers, 0L, utf8Bytes, byteOffset, utf8Bytes.size
            ) ?: return null
            if (ranges.size < 3) {
                return null
            }
            val resultIndex = ranges[ranges.size - 1]
            val captureCount = ranges.size / 2
            val captures = ArrayList<CaptureIndex>(captureCount)
            for (i in 0 until captureCount) {
                val startByte = ranges[2 * i]
                val endByte = ranges[2 * i + 1]
                if (startByte < 0 || endByte < 0) {
                    captures.add(CaptureIndex(0, 0, 0))
                } else {
                    val startChar = string.byteToCharOffset(startByte)
                    val endChar = string.byteToCharOffset(endByte)
                    captures.add(CaptureIndex(startChar, endChar, endChar - startChar))
                }
            }
            return MatchResult(resultIndex, captures)
        } finally {
            NativeOnigReachability.keepAlive(regExps)
        }
    }

    private fun createRegExp(expression: String): NativeOnigRegExp {
        return try {
            NativeOnigRegExp(expression)
        } catch (_: IllegalArgumentException) {
            NativeOnigRegExp("^$")
        }
    }
}
