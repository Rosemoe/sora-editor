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

import io.github.rosemoe.sora.lang.brackets.BracketsProvider
import io.github.rosemoe.sora.lang.brackets.PairedBracket
import io.github.rosemoe.sora.text.Content

internal const val OFFSET_ZERO = 0L

internal fun packOffset(line: Int, column: Int): Long =
    (line.toLong() shl 32) or (column.toLong() and 0xffffffffL)

internal fun offsetLine(offset: Long): Int = (offset ushr 32).toInt()

internal fun offsetColumn(offset: Long): Int = offset.toInt()

internal fun addOffset(base: Long, length: Long): Long {
    val dl = offsetLine(length)
    return if (dl == 0) {
        packOffset(offsetLine(base), offsetColumn(base) + offsetColumn(length))
    } else {
        packOffset(offsetLine(base) + dl, offsetColumn(length))
    }
}

internal fun diffOffset(from: Long, to: Long): Long {
    val fl = offsetLine(from)
    val tl = offsetLine(to)
    return if (fl == tl) {
        packOffset(0, offsetColumn(to) - offsetColumn(from))
    } else {
        packOffset(tl - fl, offsetColumn(to))
    }
}

internal sealed class BracketNode {
    abstract val length: Long
    open val missingOpeners: Long get() = 0L
    open val height: Int get() = 0
    abstract fun canBeReused(expectedClosers: Long): Boolean
}

internal class TextNode(override val length: Long) : BracketNode() {
    override fun canBeReused(expectedClosers: Long): Boolean = true

    companion object {
        private const val SINGLE_LINE_LIMIT = 128
        private const val MULTI_LINE_MAX = 4
        private const val MULTI_COL_LIMIT = 32
        private val SINGLE_LINE = Array(SINGLE_LINE_LIMIT) { TextNode(packOffset(0, it)) }
        private val MULTI_LINE = Array(MULTI_LINE_MAX * MULTI_COL_LIMIT) { idx ->
            TextNode(packOffset(idx / MULTI_COL_LIMIT + 1, idx % MULTI_COL_LIMIT))
        }

        fun of(length: Long): TextNode {
            val l = offsetLine(length)
            val c = offsetColumn(length)
            if (l == 0 && c in 0 until SINGLE_LINE_LIMIT) return SINGLE_LINE[c]
            if (l in 1..MULTI_LINE_MAX && c in 0 until MULTI_COL_LIMIT) {
                return MULTI_LINE[(l - 1) * MULTI_COL_LIMIT + c]
            }
            return TextNode(length)
        }
    }
}

internal class BracketToken(
    val text: String,
    val openId: Int,
    val closingMask: Long,
    val colorizedMask: Long = 0L
) : BracketNode() {
    override val length: Long = packOffset(0, text.length)
    val isOpener: Boolean get() = openId >= 0
    override fun canBeReused(expectedClosers: Long): Boolean = false
}

internal class UnexpectedNode(val token: BracketToken) : BracketNode() {
    override val length: Long get() = token.length
    override val missingOpeners: Long get() = token.closingMask
    override fun canBeReused(expectedClosers: Long): Boolean = (missingOpeners and expectedClosers) == 0L
}

internal open class PairNode(
    val open: BracketToken,
    val body: BracketNode?,
    val close: BracketToken?
) : BracketNode() {
    override val length: Long = run {
        var total = open.length
        if (body != null) total = addOffset(total, body.length)
        if (close != null) total = addOffset(total, close.length)
        total
    }
    val isColorized: Boolean
        get() = if (close != null) {
            (close.colorizedMask and open.closingMask) != 0L
        } else {
            open.colorizedMask != 0L
        }

    override fun canBeReused(expectedClosers: Long): Boolean =
        close != null && (missingOpeners and expectedClosers) == 0L

    companion object {
        fun of(open: BracketToken, body: BracketNode?, close: BracketToken?): PairNode {
            val missing = body?.missingOpeners ?: 0L
            return if (missing == 0L) PairNode(open, body, close)
            else PairWithMissingNode(open, body, close, missing)
        }
    }
}

private class PairWithMissingNode(
    open: BracketToken,
    body: BracketNode?,
    close: BracketToken?,
    override val missingOpeners: Long
) : PairNode(open, body, close)

internal open class ListNode(
    height: Int,
    val c0: BracketNode,
    val c1: BracketNode,
    val c2: BracketNode? = null
) : BracketNode() {
    private val heightByte: Byte = height.toByte()
    override val height: Int get() = heightByte.toInt() and 0xff

    override val length: Long = run {
        var total = addOffset(c0.length, c1.length)
        if (c2 != null) total = addOffset(total, c2.length)
        total
    }

    override fun canBeReused(expectedClosers: Long): Boolean {
        if ((missingOpeners and expectedClosers) != 0L) return false
        var last: BracketNode = this
        while (last is ListNode) {
            last = last.c2 ?: last.c1
        }
        return last.canBeReused(expectedClosers)
    }

    companion object {
        fun of(height: Int, c0: BracketNode, c1: BracketNode, c2: BracketNode? = null): ListNode {
            val missing = c0.missingOpeners or c1.missingOpeners or (c2?.missingOpeners ?: 0L)
            return if (missing == 0L) ListNode(height, c0, c1, c2)
            else ListWithMissingNode(height, c0, c1, c2, missing)
        }
    }
}

private class ListWithMissingNode(
    height: Int,
    c0: BracketNode,
    c1: BracketNode,
    c2: BracketNode?,
    override val missingOpeners: Long
) : ListNode(height, c0, c1, c2)

internal fun concatNodes(left: BracketNode, right: BracketNode): BracketNode {
    val lh = left.height
    val rh = right.height
    return when {
        lh == rh -> ListNode.of(lh + 1, left, right)
        lh > rh -> appendRight(left as ListNode, right)
        else -> prependLeft(left, right as ListNode)
    }
}

private fun appendRight(node: ListNode, right: BracketNode): BracketNode {
    val h = node.height
    if (h == right.height + 1) {
        return if (node.c2 == null) {
            ListNode.of(h, node.c0, node.c1, right)
        } else {
            ListNode.of(h + 1, ListNode.of(h, node.c0, node.c1), ListNode.of(h, node.c2, right))
        }
    }
    val last = (node.c2 ?: node.c1) as ListNode
    val merged = appendRight(last, right)
    if (merged.height == last.height) {
        return if (node.c2 == null) {
            ListNode.of(h, node.c0, merged)
        } else {
            ListNode.of(h, node.c0, node.c1, merged)
        }
    }
    val split = merged as ListNode
    return if (node.c2 == null) {
        ListNode.of(h, node.c0, split.c0, split.c1)
    } else {
        ListNode.of(h + 1, ListNode.of(h, node.c0, node.c1), ListNode.of(h, split.c0, split.c1))
    }
}

private fun prependLeft(left: BracketNode, node: ListNode): BracketNode {
    val h = node.height
    if (h == left.height + 1) {
        return if (node.c2 == null) {
            ListNode.of(h, left, node.c0, node.c1)
        } else {
            ListNode.of(h + 1, ListNode.of(h, left, node.c0), ListNode.of(h, node.c1, node.c2))
        }
    }
    val first = node.c0 as ListNode
    val merged = prependLeft(left, first)
    if (merged.height == first.height) {
        return ListNode.of(h, merged, node.c1, node.c2)
    }
    val split = merged as ListNode
    return if (node.c2 == null) {
        ListNode.of(h, split.c0, split.c1, node.c1)
    } else {
        ListNode.of(h + 1, ListNode.of(h, split.c0, split.c1), ListNode.of(h, node.c1, node.c2))
    }
}

internal fun buildListNode(buf: ArrayList<BracketNode>, base: Int): BracketNode? {
    val initial = buf.size - base
    if (initial == 0) return null
    if (initial == 1) return buf.removeAt(base)
    while (buf.size - base > 1) {
        var write = base
        var i = base
        val end = buf.size
        var mergedAny = false
        while (i < end) {
            val h = buf[i].height
            var j = i + 1
            while (j < end && buf[j].height == h) j++
            if (j - i == 1) {
                buf[write++] = buf[i]
            } else {
                mergedAny = true
                var k = i
                while (k < j) {
                    val rem = j - k
                    if (rem == 2 || rem == 4) {
                        buf[write++] = ListNode.of(h + 1, buf[k], buf[k + 1])
                        k += 2
                    } else {
                        buf[write++] = ListNode.of(h + 1, buf[k], buf[k + 1], buf[k + 2])
                        k += 3
                    }
                }
            }
            i = j
        }
        while (buf.size > write) buf.removeAt(buf.lastIndex)
        if (!mergedAny) {
            var acc = buf[base]
            for (idx in base + 1 until buf.size) {
                acc = concatNodes(acc, buf[idx])
            }
            while (buf.size > base) buf.removeAt(buf.lastIndex)
            return acc
        }
    }
    return buf.removeAt(base)
}

internal fun BracketNode.forEachColorizedInRange(
    rangeStart: Long,
    rangeEnd: Long,
    consumer: BracketsProvider.BracketConsumer
) {
    visitColorized(this, OFFSET_ZERO, 0, rangeStart, rangeEnd, consumer)
}

private fun visitColorized(
    node: BracketNode,
    offset: Long,
    level: Int,
    rangeStart: Long,
    rangeEnd: Long,
    consumer: BracketsProvider.BracketConsumer
) {
    if (offset > rangeEnd || addOffset(offset, node.length) < rangeStart) return
    when (node) {
        is ListNode -> {
            var childOffset = offset
            visitColorized(node.c0, childOffset, level, rangeStart, rangeEnd, consumer)
            childOffset = addOffset(childOffset, node.c0.length)
            if (childOffset > rangeEnd) return
            visitColorized(node.c1, childOffset, level, rangeStart, rangeEnd, consumer)
            val c2 = node.c2 ?: return
            childOffset = addOffset(childOffset, node.c1.length)
            if (childOffset > rangeEnd) return
            visitColorized(c2, childOffset, level, rangeStart, rangeEnd, consumer)
        }
        is PairNode -> {
            val openEnd = addOffset(offset, node.open.length)
            val body = node.body
            val closeStart = if (body != null) addOffset(openEnd, body.length) else openEnd
            val close = node.close
            val colorized = node.isColorized
            if (colorized && offset <= rangeEnd && openEnd >= rangeStart) {
                consumer.accept(
                    offsetLine(offset), offsetColumn(offset),
                    offsetLine(openEnd), offsetColumn(openEnd),
                    if (close == null) BracketsProvider.UNEXPECTED_LEVEL else level
                )
            }
            if (body != null) {
                visitColorized(body, openEnd, if (colorized) level + 1 else level, rangeStart, rangeEnd, consumer)
            }
            if (colorized && close != null) {
                val closeEnd = addOffset(closeStart, close.length)
                if (closeStart <= rangeEnd && closeEnd >= rangeStart) {
                    consumer.accept(
                        offsetLine(closeStart), offsetColumn(closeStart),
                        offsetLine(closeEnd), offsetColumn(closeEnd),
                        level
                    )
                }
            }
        }
        is UnexpectedNode -> {
            if (node.token.colorizedMask != 0L) {
                val end = addOffset(offset, node.length)
                if (offset <= rangeEnd && end >= rangeStart) {
                    consumer.accept(
                        offsetLine(offset), offsetColumn(offset),
                        offsetLine(end), offsetColumn(end),
                        BracketsProvider.UNEXPECTED_LEVEL
                    )
                }
            }
        }
        else -> Unit
    }
}

internal fun BracketNode.findPairedBracketAt(text: Content, cursor: Long): PairedBracket? =
    findPair(this, OFFSET_ZERO, 0, cursor, text)

private fun findPair(
    node: BracketNode,
    offset: Long,
    level: Int,
    cursor: Long,
    text: Content
): PairedBracket? {
    if (cursor < offset || cursor > addOffset(offset, node.length)) return null
    return when (node) {
        is ListNode -> {
            var childOffset = offset
            findPair(node.c0, childOffset, level, cursor, text)?.let { return it }
            childOffset = addOffset(childOffset, node.c0.length)
            if (cursor < childOffset) return null
            findPair(node.c1, childOffset, level, cursor, text)?.let { return it }
            val c2 = node.c2 ?: return null
            childOffset = addOffset(childOffset, node.c1.length)
            if (cursor < childOffset) return null
            findPair(c2, childOffset, level, cursor, text)
        }
        is PairNode -> {
            val openEnd = addOffset(offset, node.open.length)
            val body = node.body
            val closeStart = if (body != null) addOffset(openEnd, body.length) else openEnd
            val close = node.close
            if (close != null) {
                val closeEnd = addOffset(closeStart, close.length)
                if ((cursor in offset..openEnd) || (cursor in closeStart..closeEnd)) {
                    return PairedBracket(
                        text.getCharIndex(offsetLine(offset), offsetColumn(offset)),
                        node.open.text.length,
                        text.getCharIndex(offsetLine(closeStart), offsetColumn(closeStart)),
                        close.text.length,
                        level
                    )
                }
            }
            if (body != null) {
                findPair(body, openEnd, if (node.isColorized) level + 1 else level, cursor, text)
            } else {
                null
            }
        }
        else -> null
    }
}
