/*******************************************************************************
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2024  Rosemoe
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

package io.github.rosemoe.sora.editor.ts

import com.itsaky.androidide.treesitter.TSNode
import com.itsaky.androidide.treesitter.TSQuery
import com.itsaky.androidide.treesitter.TSQueryCursor
import com.itsaky.androidide.treesitter.TSQueryMatch
import io.github.rosemoe.sora.lang.brackets.BracketsProvider
import io.github.rosemoe.sora.lang.brackets.PairedBracket
import io.github.rosemoe.sora.text.Content
import java.lang.Math.max

class TsBracketPairs @JvmOverloads constructor(
    private val safeTree: SafeTsTree,
    private val languageSpec: TsLanguageSpec,
    private val documentVersion: Long = -1L,
    private val colorizationEnabled: Boolean = false
) : BracketsProvider {

    private val openCaptureId: Int
    private val closeCaptureId: Int

    init {
        var open = -1
        var close = -1
        val query = languageSpec.bracketsQuery
        if (query.canAccess()) {
            for (i in 0 until query.captureCount) {
                when (query.getCaptureNameForId(i)) {
                    OPEN_NAME -> open = i
                    CLOSE_NAME -> close = i
                }
            }
        }
        openCaptureId = open
        closeCaptureId = close
    }

    companion object {
        val OPEN_NAME = "editor.brackets.open"
        val CLOSE_NAME = "editor.brackets.close"
        private const val ANCESTOR_SCAN_EDGE = 8
    }

    override fun isReadyFor(text: Content): Boolean {
        if (documentVersion >= 0L && text.documentVersion != documentVersion) {
            return false
        }
        return safeTree.accessTree { tree ->
            !tree.closed && tree.rootNode.let { it.canAccess() && !it.hasChanges() }
        } ?: false
    }

    override fun getPairedBracketAt(text: Content, index: Int): PairedBracket? {
        val query = languageSpec.bracketsQuery
        if (openCaptureId < 0 || closeCaptureId < 0 || !query.canAccess() || query.patternCount == 0) {
            return null
        }
        TSQueryCursor.create().use { cursor ->
            return safeTree.accessTree { tree ->
                if (tree.closed) return@accessTree null
                val rootNode = tree.rootNode
                if (!rootNode.canAccess() || rootNode.hasChanges()) {
                    return@accessTree null
                }

                cursor.setByteRange(max(0, index - 1) * 2, index * 2 + 1)
                findPairedInSubtree(cursor, query, rootNode, text, index)?.let { return@accessTree it }

                // Fallback for unrooted sibling patterns (e.g. ("{" @open "}" @close)) when cursor is on the closer
                val probes = if (index > 0) intArrayOf(index * 2, (index - 1) * 2) else intArrayOf(index * 2)
                for (probeByte in probes) {
                    val leaf = rootNode.getDescendantForByteRange(probeByte, probeByte + 1)
                    if (!leaf.canAccess() || leaf.isNull) continue
                    val parent = leaf.parent
                    if (!parent.canAccess() || parent.isNull) continue
                    findPairedFromEarlierSiblings(cursor, query, parent, leaf.startByte, text, index)?.let {
                        return@accessTree it
                    }
                }
                null
            }
        }
    }

    override fun forEachColorizedBracket(
        text: Content,
        startLine: Int,
        endLine: Int,
        consumer: BracketsProvider.BracketConsumer
    ) {
        if (!colorizationEnabled || openCaptureId < 0 || closeCaptureId < 0) return
        val query = languageSpec.bracketsQuery
        if (!query.canAccess() || query.patternCount == 0) return
        if (documentVersion >= 0L && text.documentVersion != documentVersion) return
        val lineCount = text.lineCount
        if (lineCount == 0 || text.length == 0) return

        val clampedStartLine = startLine.coerceIn(0, lineCount - 1)
        val clampedEndLine = endLine.coerceIn(clampedStartLine, lineCount - 1)
        val startByte = text.getCharIndex(clampedStartLine, 0) * 2
        val endChar = text.getCharIndex(clampedEndLine, text.getColumnCount(clampedEndLine))
        val endByte = max(startByte + 2, endChar * 2)

        val pairs = ArrayList<MatchedPair>(64)
        TSQueryCursor.create().use { cursor ->
            safeTree.accessTree { tree ->
                if (tree.closed) return@accessTree
                val rootNode = tree.rootNode
                if (!rootNode.canAccess() || rootNode.hasChanges()) return@accessTree

                cursor.setByteRange(startByte, endByte)
                collectMatches(cursor, query, rootNode, text, pairs, startByte, endByte, minCloseEndByte = -1)

                if (startByte > 0) {
                    collectEnclosingAncestorPairs(cursor, query, rootNode, startByte, endByte, text, pairs)
                }
            }
        }

        if (pairs.isEmpty()) return
        pairs.sort()

        var closeStack = IntArray(32)
        var depth = 0
        var prevOpen = -1
        var prevClose = -1
        for (i in 0 until pairs.size) {
            val pair = pairs[i]
            if (pair.openStartByte == prevOpen && pair.closeStartByte == prevClose) {
                continue
            }
            prevOpen = pair.openStartByte
            prevClose = pair.closeStartByte

            while (depth > 0 && closeStack[depth - 1] <= pair.openStartByte) {
                depth--
            }
            val level = depth
            if (depth == closeStack.size) {
                closeStack = closeStack.copyOf(closeStack.size * 2)
            }
            closeStack[depth++] = pair.closeEndByte

            if (pair.openStartRow >= 0 && pair.openEndRow >= clampedStartLine && pair.openStartRow <= clampedEndLine) {
                consumer.accept(
                    pair.openStartRow,
                    pair.openStartCol,
                    pair.openEndRow,
                    pair.openEndCol,
                    if (pair.unclosed) BracketsProvider.UNEXPECTED_LEVEL else level
                )
            }
            if (!pair.unclosed && pair.closeStartRow >= 0 && pair.closeEndRow >= clampedStartLine && pair.closeStartRow <= clampedEndLine) {
                consumer.accept(
                    pair.closeStartRow,
                    pair.closeStartCol,
                    pair.closeEndRow,
                    pair.closeEndCol,
                    level
                )
            }
        }
    }

    private fun findPairedInSubtree(
        cursor: TSQueryCursor,
        query: TSQuery,
        target: TSNode,
        text: Content,
        index: Int
    ): PairedBracket? {
        cursor.exec(query, target)
        var match = cursor.nextMatch()
        while (match != null) {
            if (languageSpec.bracketsPredicator.doPredicate(languageSpec.predicates, text, match)) {
                val pair = extractPairedAt(match, index)
                if (pair != null) return pair
            }
            match = cursor.nextMatch()
        }
        return null
    }

    private fun findPairedFromEarlierSiblings(
        cursor: TSQueryCursor,
        query: TSQuery,
        parent: TSNode,
        beforeByte: Int,
        text: Content,
        index: Int
    ): PairedBracket? {
        val childCount = parent.childCount
        val limit = findChildIndexBefore(parent, childCount, beforeByte)
        if (limit <= 0) return null
        var failedSymbols = IntArray(8)
        var failedCount = 0
        val headEnd = minOf(limit, ANCESTOR_SCAN_EDGE)
        val tailStart = maxOf(headEnd, limit - ANCESTOR_SCAN_EDGE)
        for (pass in 0..1) {
            val from = if (pass == 0) 0 else tailStart
            val to = if (pass == 0) headEnd else limit
            for (i in from until to) {
                val child = parent.getChild(i)
                if (!child.canAccess() || child.isNull) continue
                if (child.endByte > beforeByte) break
                if (child.childCount != 0) continue
                val symbol = child.symbol.toInt()
                if (containsInt(failedSymbols, failedCount, symbol)) continue

                cursor.setByteRange(child.startByte, child.endByte)
                cursor.exec(query, parent)
                var foundAny = false
                var match = cursor.nextMatch()
                while (match != null) {
                    if (languageSpec.bracketsPredicator.doPredicate(languageSpec.predicates, text, match)) {
                        foundAny = true
                        val pair = extractPairedAt(match, index)
                        if (pair != null) return pair
                    }
                    match = cursor.nextMatch()
                }
                if (!foundAny) {
                    if (failedCount == failedSymbols.size) {
                        failedSymbols = failedSymbols.copyOf(failedSymbols.size * 2)
                    }
                    failedSymbols[failedCount++] = symbol
                }
            }
        }
        return null
    }

    private fun extractPairedAt(match: TSQueryMatch, index: Int): PairedBracket? {
        var openNode: TSNode? = null
        var closeNode: TSNode? = null
        for (capture in match.captures) {
            when (capture.index) {
                openCaptureId -> openNode = capture.node
                closeCaptureId -> closeNode = capture.node
            }
        }
        if (openNode == null || closeNode == null) return null
        if (!openNode.canAccess() || !closeNode.canAccess()) return null
        if (openNode.isMissing || closeNode.isMissing) return null
        val oStart = openNode.startByte
        val oEnd = openNode.endByte
        val cStart = closeNode.startByte
        val cEnd = closeNode.endByte
        if (oEnd <= oStart || cEnd <= cStart || oEnd > cStart) return null
        val hitOpen = index >= oStart / 2 && index <= oEnd / 2
        val hitClose = index >= cStart / 2 && index <= cEnd / 2
        if (!hitOpen && !hitClose) return null
        return PairedBracket(oStart / 2, (oEnd - oStart) / 2, cStart / 2, (cEnd - cStart) / 2)
    }

    private fun collectEnclosingAncestorPairs(
        cursor: TSQueryCursor,
        query: TSQuery,
        rootNode: TSNode,
        startByte: Int,
        endByte: Int,
        text: Content,
        out: ArrayList<MatchedPair>
    ) {
        var failedSymbols = IntArray(8)
        var ancestor: TSNode? = rootNode.getDescendantForByteRange(startByte, startByte)
        while (ancestor != null && ancestor.canAccess() && !ancestor.isNull) {
            if (ancestor.startByte < startByte) {
                val childCount = ancestor.childCount
                val limit = findChildIndexBefore(ancestor, childCount, startByte)
                var failedCount = 0
                val headEnd = minOf(limit, ANCESTOR_SCAN_EDGE)
                val tailStart = maxOf(headEnd, limit - ANCESTOR_SCAN_EDGE)
                for (pass in 0..1) {
                    val from = if (pass == 0) 0 else tailStart
                    val to = if (pass == 0) headEnd else limit
                    for (i in from until to) {
                        val child = ancestor.getChild(i)
                        if (!child.canAccess() || child.isNull) continue
                        if (child.endByte > startByte) break
                        if (child.childCount != 0) continue
                        val symbol = child.symbol.toInt()
                        if (containsInt(failedSymbols, failedCount, symbol)) continue

                        val sizeBefore = out.size
                        cursor.setByteRange(child.startByte, child.endByte)
                        collectMatches(cursor, query, ancestor, text, out, startByte, endByte, minCloseEndByte = startByte)
                        if (out.size == sizeBefore) {
                            if (failedCount == failedSymbols.size) {
                                failedSymbols = failedSymbols.copyOf(failedSymbols.size * 2)
                            }
                            failedSymbols[failedCount++] = symbol
                        }
                    }
                }
            }
            ancestor = ancestor.parent
        }
    }

    private fun findChildIndexBefore(parent: TSNode, childCount: Int, targetByte: Int): Int {
        if (childCount <= ANCESTOR_SCAN_EDGE * 2) return childCount
        var lo = 0
        var hi = childCount
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val child = parent.getChild(mid)
            if (child.canAccess() && !child.isNull && child.endByte <= targetByte) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        return lo
    }

    private fun collectMatches(
        cursor: TSQueryCursor,
        query: TSQuery,
        target: TSNode,
        text: Content,
        out: ArrayList<MatchedPair>,
        viewStartByte: Int,
        viewEndByte: Int,
        minCloseEndByte: Int
    ) {
        cursor.exec(query, target)
        var match = cursor.nextMatch()
        while (match != null) {
            if (languageSpec.bracketsPredicator.doPredicate(languageSpec.predicates, text, match)) {
                var openNode: TSNode? = null
                var closeNode: TSNode? = null
                for (capture in match.captures) {
                    when (capture.index) {
                        openCaptureId -> openNode = capture.node
                        closeCaptureId -> closeNode = capture.node
                    }
                }
                if (openNode != null && closeNode != null && openNode.canAccess() && closeNode.canAccess() && !openNode.isMissing) {
                    val oStart = openNode.startByte
                    val oEnd = openNode.endByte
                    val cStart = closeNode.startByte
                    val cEnd = closeNode.endByte
                    val openVisible = oEnd > viewStartByte && oStart < viewEndByte
                    if (closeNode.isMissing) {
                        if (oEnd > oStart && oEnd <= cStart && cStart > minCloseEndByte) {
                            val os = if (openVisible) openNode.startPoint else null
                            val oe = if (openVisible) openNode.endPoint else null
                            out.add(
                                MatchedPair(
                                    oStart, oEnd,
                                    os?.row ?: -1, if (os != null) os.column / 2 else -1,
                                    oe?.row ?: -1, if (oe != null) oe.column / 2 else -1,
                                    cStart, cStart, -1, -1, -1, -1,
                                    unclosed = true
                                )
                            )
                        }
                    } else if (oEnd > oStart && cEnd > cStart && oEnd <= cStart && cEnd > minCloseEndByte) {
                        val closeVisible = cEnd > viewStartByte && cStart < viewEndByte
                        val os = if (openVisible) openNode.startPoint else null
                        val oe = if (openVisible) openNode.endPoint else null
                        val cs = if (closeVisible) closeNode.startPoint else null
                        val ce = if (closeVisible) closeNode.endPoint else null
                        out.add(
                            MatchedPair(
                                oStart, oEnd,
                                os?.row ?: -1, if (os != null) os.column / 2 else -1,
                                oe?.row ?: -1, if (oe != null) oe.column / 2 else -1,
                                cStart, cEnd,
                                cs?.row ?: -1, if (cs != null) cs.column / 2 else -1,
                                ce?.row ?: -1, if (ce != null) ce.column / 2 else -1,
                                unclosed = false
                            )
                        )
                    }
                }
            }
            match = cursor.nextMatch()
        }
    }

    private fun containsInt(arr: IntArray, count: Int, value: Int): Boolean {
        for (i in 0 until count) {
            if (arr[i] == value) return true
        }
        return false
    }

    private class MatchedPair(
        val openStartByte: Int,
        val openEndByte: Int,
        val openStartRow: Int,
        val openStartCol: Int,
        val openEndRow: Int,
        val openEndCol: Int,
        val closeStartByte: Int,
        val closeEndByte: Int,
        val closeStartRow: Int,
        val closeStartCol: Int,
        val closeEndRow: Int,
        val closeEndCol: Int,
        val unclosed: Boolean
    ) : Comparable<MatchedPair> {
        override fun compareTo(other: MatchedPair): Int {
            val cmp = openStartByte.compareTo(other.openStartByte)
            return if (cmp != 0) cmp else other.closeEndByte.compareTo(closeEndByte)
        }
    }
}
