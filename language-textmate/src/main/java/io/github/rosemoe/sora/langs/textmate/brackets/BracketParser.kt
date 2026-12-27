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

import io.github.rosemoe.sora.lang.styling.EmptyReader
import io.github.rosemoe.sora.lang.styling.Spans
import io.github.rosemoe.sora.text.Content
import org.eclipse.tm4e.core.internal.grammar.tokenattrs.StandardTokenType

internal class BracketEdit(val start: Long, val oldEnd: Long, val newEnd: Long) {
    fun toOldOffset(newOffset: Long): Long =
        if (newOffset < start) newOffset else addOffset(oldEnd, diffOffset(newEnd, newOffset))

    fun toNewOffset(oldOffset: Long): Long =
        if (oldOffset < start) oldOffset else addOffset(newEnd, diffOffset(oldEnd, oldOffset))
}

internal class BracketTokenizer(
    private val content: Content,
    spans: Spans,
    private val brackets: BracketTokens
) : AutoCloseable {

    private val reader = if (spans.lineCount == 0) EmptyReader.getInstance() else spans.read()
    private val documentEnd = packOffset(
        content.lineCount - 1,
        content.getColumnCount(content.lineCount - 1)
    )
    private var cached: BracketNode? = null
    private var loadedLine = -1
    private var segment = 0
    private var spanCount = 0

    var textLimit: Long = -1L
    var offset: Long = OFFSET_ZERO
        private set

    fun skip(length: Long) {
        offset = addOffset(offset, length)
        cached = null
        textLimit = -1L
    }

    fun read(): BracketNode? = peek()?.also { skip(it.length) }

    fun peek(): BracketNode? {
        cached?.let { return it }
        if (offset >= documentEnd) return null

        val start = offset
        val limit = textLimit
        var cursor = start
        var scanned = 0
        var linesCrossed = 0

        while (cursor < documentEnd && scanned < MAX_TEXT_CHARS && linesCrossed < MAX_TEXT_LINES &&
            (limit < 0L || cursor < limit)
        ) {
            val line = offsetLine(cursor)
            val column = offsetColumn(cursor)
            val text = content.getLine(line)
            if (column == text.length) {
                cursor = packOffset(line + 1, 0)
                linesCrossed++
                scanned++
                continue
            }
            if (loadedLine != line) {
                reader.moveToLine(line)
                loadedLine = line
                segment = 0
                spanCount = reader.spanCount
            }
            while (segment + 1 < spanCount && reader.getSpanAt(segment + 1).column <= column) segment++
            val type = tokenTypeAt(segment)
            while (segment + 1 < spanCount && tokenTypeAt(segment + 1) == type) segment++
            val segmentEnd = if (segment + 1 < spanCount) {
                reader.getSpanAt(segment + 1).column.coerceAtMost(text.length)
            } else {
                text.length
            }
            val limitCol = if (limit >= 0L && offsetLine(limit) == line) offsetColumn(limit) else Int.MAX_VALUE
            val scanEnd = minOf(segmentEnd, column + (MAX_TEXT_CHARS - scanned), limitCol)
            if (scanEnd <= column) break

            if (type != StandardTokenType.Other) {
                cursor = packOffset(line, scanEnd)
                scanned += scanEnd - column
                continue
            }

            val candidate = brackets.nextCandidate(text, column, scanEnd)
            if (candidate >= scanEnd) {
                cursor = packOffset(line, scanEnd)
                scanned += scanEnd - column
                continue
            }
            cursor = packOffset(line, candidate)
            scanned += candidate - column
            val token = brackets.at(text, candidate, segmentEnd)
            if (token != null) {
                cached = if (cursor == start) token else TextNode.of(diffOffset(start, cursor))
                return cached
            }
            cursor = packOffset(line, candidate + 1)
            scanned++
        }
        return TextNode.of(diffOffset(start, cursor)).also { cached = it }
    }

    private fun tokenTypeAt(index: Int): Int =
        if (spanCount == 0) StandardTokenType.Other
        else reader.getSpanAt(index).extra as? Int ?: StandardTokenType.Other

    override fun close() {
        reader.moveToLine(-1)
    }

    private companion object {
        const val MAX_TEXT_CHARS = 4096
        const val MAX_TEXT_LINES = 64
    }
}

internal class BracketTreeReader(root: BracketNode) {
    private var stackNodes = arrayOfNulls<BracketNode>(16)
    private var stackOffsets = LongArray(16)
    private var stackSize = 1

    init {
        stackNodes[0] = root
        stackOffsets[0] = OFFSET_ZERO
    }

    val nextOffset: Long
        get() = if (stackSize == 0) -1L else stackOffsets[stackSize - 1]

    fun read(targetOldOffset: Long, maxEndOffset: Long, expectedClosers: Long): BracketNode? {
        while (stackSize != 0) {
            val top = stackSize - 1
            val node = stackNodes[top]!!
            val nodeOffset = stackOffsets[top]
            if (nodeOffset > targetOldOffset) return null
            stackNodes[--stackSize] = null
            val nodeEnd = addOffset(nodeOffset, node.length)
            if (nodeEnd <= targetOldOffset) continue
            if (nodeOffset == targetOldOffset &&
                node.canBeReused(expectedClosers) &&
                (maxEndOffset < 0L || nodeEnd < maxEndOffset)
            ) {
                return node
            }
            when (node) {
                is ListNode -> {
                    ensureCapacity(3)
                    val o1 = addOffset(nodeOffset, node.c0.length)
                    val c2 = node.c2
                    if (c2 != null) {
                        val o2 = addOffset(o1, node.c1.length)
                        push(c2, o2)
                    }
                    push(node.c1, o1)
                    push(node.c0, nodeOffset)
                }
                is PairNode -> {
                    ensureCapacity(3)
                    val bodyStart = addOffset(nodeOffset, node.open.length)
                    val body = node.body
                    val close = node.close
                    if (close != null) {
                        val closeStart = if (body != null) addOffset(bodyStart, body.length) else bodyStart
                        push(close, closeStart)
                    }
                    if (body != null) {
                        push(body, bodyStart)
                    }
                    push(node.open, nodeOffset)
                }
                else -> Unit
            }
        }
        return null
    }

    private fun push(node: BracketNode, offset: Long) {
        stackNodes[stackSize] = node
        stackOffsets[stackSize] = offset
        stackSize++
    }

    private fun ensureCapacity(extra: Int) {
        val needed = stackSize + extra
        if (needed > stackNodes.size) {
            val cap = maxOf(needed, stackNodes.size * 2)
            stackNodes = stackNodes.copyOf(cap)
            stackOffsets = stackOffsets.copyOf(cap)
        }
    }
}

internal class BracketParser(
    private val tokenizer: BracketTokenizer,
    private val tokens: BracketTokens,
    oldRoot: BracketNode? = null,
    private val edit: BracketEdit? = null
) {
    private val oldReader = if (oldRoot != null && edit != null) BracketTreeReader(oldRoot) else null
    private val nodeStack = ArrayList<BracketNode>(64)

    fun parse(): BracketNode = parseList(0L, 0) ?: TextNode.of(OFFSET_ZERO)

    private fun parseList(expectedClosers: Long, depth: Int): BracketNode? {
        val base = nodeStack.size
        while (true) {
            val reused = tryReuse(expectedClosers)
            if (reused != null) {
                nodeStack.add(reused)
                continue
            }
            tokenizer.textLimit = computeTextLimit()
            val next = tokenizer.peek() ?: break
            if (next is BracketToken && !next.isOpener) {
                if ((next.closingMask and expectedClosers) != 0L) break
                tokenizer.read()
                nodeStack.add(UnexpectedNode(next))
            } else if (next is BracketToken) {
                tokenizer.read()
                nodeStack.add(parsePair(next, expectedClosers, depth))
            } else {
                tokenizer.read()
                nodeStack.add(next)
            }
        }
        return buildListNode(nodeStack, base)
    }

    private fun parsePair(open: BracketToken, expectedClosers: Long, depth: Int): BracketNode {
        if (depth >= MAX_NESTING) {
            return TextNode.of(open.length)
        }
        val body = parseList(expectedClosers or open.closingMask, depth + 1)
        val closer = tokenizer.peek() as? BracketToken
        if (closer != null && !closer.isOpener && (closer.closingMask and open.closingMask) != 0L) {
            tokenizer.read()
            return tokens.pairOf(open, body, closer)
        }
        return PairNode.of(open, body, null)
    }

    private fun tryReuse(expectedClosers: Long): BracketNode? {
        val reader = oldReader ?: return null
        val edit = edit ?: return null
        val pos = tokenizer.offset
        if (pos >= edit.start && pos < edit.newEnd) return null
        val oldPos = edit.toOldOffset(pos)
        val maxEnd = if (pos < edit.start) edit.start else -1L
        val node = reader.read(oldPos, maxEnd, expectedClosers) ?: return null
        tokenizer.skip(node.length)
        return node
    }

    private fun computeTextLimit(): Long {
        val reader = oldReader ?: return -1L
        val edit = edit ?: return -1L
        val pos = tokenizer.offset
        if (pos < edit.start) {
            val nextOld = reader.nextOffset
            return if (nextOld in 0L until edit.start && nextOld > pos) nextOld else edit.start
        }
        if (pos < edit.newEnd) {
            return edit.newEnd
        }
        val nextOld = reader.nextOffset
        if (nextOld < edit.oldEnd) return -1L
        val mapped = edit.toNewOffset(nextOld)
        return if (mapped > pos) mapped else -1L
    }

    private companion object {
        const val MAX_NESTING = 150
    }
}
