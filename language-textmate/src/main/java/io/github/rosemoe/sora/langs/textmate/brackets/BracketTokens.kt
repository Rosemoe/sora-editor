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
 *
 *     Please contact Rosemoe by email 2073412493@qq.com if you need
 *     additional information or have any questions
 ******************************************************************************/

package io.github.rosemoe.sora.langs.textmate.brackets

import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration
import java.util.Locale

internal class BracketTokens(configuration: LanguageConfiguration) {

    private var asciiLow = 0L
    private var asciiHigh = 0L
    private val asciiBuckets = arrayOfNulls<Array<BracketToken>>(128)
    private val nonAsciiBuckets: Map<Char, Array<BracketToken>>?
    private val leafPairs = HashMap<Long, Array<PairNode?>>()

    val isEmpty: Boolean

    init {
        val ordinary = configuration.brackets.orEmpty()
        val colorized = configuration.colorizedBracketPairs
            ?: ordinary.filterNot { it.open == "<" && it.close == ">" }
        val pairs = (ordinary + colorized).filter { it.open.isNotEmpty() && it.close.isNotEmpty() }

        val openIds = LinkedHashMap<String, Int>()
        for (pair in pairs) {
            val key = pair.open.lowercase(Locale.ROOT)
            if (key !in openIds && openIds.size < 64) {
                openIds[key] = openIds.size
            }
        }

        var colorizedOpenMask = 0L
        for (pair in colorized) {
            val openId = openIds[pair.open.lowercase(Locale.ROOT)] ?: continue
            colorizedOpenMask = colorizedOpenMask or (1L shl openId)
        }

        val tokens = LinkedHashMap<String, BracketToken>()
        for ((text, id) in openIds) {
            val mask = 1L shl id
            tokens[text] = BracketToken(text, id, mask, colorizedOpenMask and mask)
        }
        val closeGroups = LinkedHashMap<String, LongArray>()
        for (pair in pairs) {
            val openId = openIds[pair.open.lowercase(Locale.ROOT)] ?: continue
            val closeKey = pair.close.lowercase(Locale.ROOT)
            val masks = closeGroups.getOrPut(closeKey) { LongArray(2) }
            masks[0] = masks[0] or (1L shl openId)
        }
        for (pair in colorized) {
            val openId = openIds[pair.open.lowercase(Locale.ROOT)] ?: continue
            val closeKey = pair.close.lowercase(Locale.ROOT)
            closeGroups[closeKey]?.let { it[1] = it[1] or (1L shl openId) }
        }
        for ((text, masks) in closeGroups) {
            tokens[text] = BracketToken(text, -1, masks[0], masks[1])
        }

        val grouped = tokens.values.groupBy { it.text[0] }
        var extra: HashMap<Char, Array<BracketToken>>? = null
        for ((firstChar, list) in grouped) {
            val sorted = list.sortedByDescending { it.text.length }.toTypedArray()
            val code = firstChar.code
            if (code < 128) {
                asciiBuckets[code] = sorted
                if (code < 64) asciiLow = asciiLow or (1L shl code)
                else asciiHigh = asciiHigh or (1L shl (code - 64))
            } else {
                if (extra == null) extra = HashMap()
                extra[firstChar] = sorted
            }
        }
        nonAsciiBuckets = extra
        isEmpty = tokens.isEmpty()

        for (pair in pairs) {
            val open = tokens[pair.open.lowercase(Locale.ROOT)] ?: continue
            val close = tokens[pair.close.lowercase(Locale.ROOT)] ?: continue
            if (open.isOpener && !close.isOpener) {
                val key = pairKey(open, close)
                if (!leafPairs.containsKey(key)) {
                    val arr = arrayOfNulls<PairNode>(LEAF_PAIR_CACHE_SIZE)
                    arr[0] = PairNode(open, null, close)
                    leafPairs[key] = arr
                }
            }
        }
    }

    fun pairOf(open: BracketToken, body: BracketNode?, close: BracketToken): PairNode {
        if (body == null) {
            val arr = leafPairs[pairKey(open, close)]
            return arr?.get(0) ?: PairNode(open, null, close)
        }
        if (body is TextNode && offsetLine(body.length) == 0) {
            val cols = offsetColumn(body.length)
            if (cols in 1 until LEAF_PAIR_CACHE_SIZE) {
                val arr = leafPairs[pairKey(open, close)]
                if (arr != null) {
                    return arr[cols] ?: PairNode(open, body, close).also { arr[cols] = it }
                }
            }
        }
        return PairNode.of(open, body, close)
    }

    private fun pairKey(open: BracketToken, close: BracketToken): Long =
        (open.openId.toLong() shl 32) or (System.identityHashCode(close).toLong() and 0xffffffffL)

    fun nextCandidate(text: CharSequence, column: Int, end: Int): Int {
        var i = column
        val low = asciiLow
        val high = asciiHigh
        val extra = nonAsciiBuckets
        if (extra == null) {
            while (i < end) {
                val c = text[i].code
                if (c < 128) {
                    val lc = if (c in 65..90) c + 32 else c
                    val hit = if (lc < 64) (low ushr lc) and 1L else (high ushr (lc - 64)) and 1L
                    if (hit != 0L) return i
                }
                i++
            }
            return end
        }
        while (i < end) {
            val ch = text[i]
            val c = ch.code
            if (c < 128) {
                val lc = if (c in 65..90) c + 32 else c
                val hit = if (lc < 64) (low ushr lc) and 1L else (high ushr (lc - 64)) and 1L
                if (hit != 0L) return i
            } else if (extra.containsKey(ch.lowercaseChar())) {
                return i
            }
            i++
        }
        return end
    }

    fun at(text: CharSequence, column: Int, end: Int): BracketToken? {
        val ch = text[column]
        val c = ch.code
        val candidates = if (c < 128) {
            val lc = if (c in 65..90) c + 32 else c
            asciiBuckets[lc]
        } else {
            nonAsciiBuckets?.get(ch.lowercaseChar())
        } ?: return null
        for (token in candidates) {
            if (matches(text, column, end, token)) return token
        }
        return null
    }

    private fun matches(text: CharSequence, column: Int, end: Int, token: BracketToken): Boolean {
        val len = token.text.length
        if (column + len > end) return false
        if (!text.regionMatches(column, token.text, 0, len, ignoreCase = true)) return false
        if (isWordEdge(token.text[0]) && column > 0 && isWord(text[column - 1])) return false
        if (isWordEdge(token.text[len - 1]) && column + len < text.length && isWord(text[column + len])) {
            return false
        }
        return true
    }

    private fun isWord(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
    private fun isWordEdge(c: Char) = isWord(c) || c == ' '

    private companion object {
        const val LEAF_PAIR_CACHE_SIZE = 64
    }
}
