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
 */
package io.github.rosemoe.sora.lang.styling.util

import java.util.Collections

interface RangeAnchoredObject {
    var startLine: Int
    var startColumn: Int
    var endLine: Int
    var endColumn: Int
    val pruneWhenEmpty: Boolean get() = true
}

/**
 * Container for text-range-anchored objects (line/column start and end).
 * Sibling of [PointAnchoredContainer] with prefix-max line indexing for O(log N + K) queries.
 */
open class RangeAnchoredContainer<T : RangeAnchoredObject> @JvmOverloads constructor(
    private val copyOnAdd: Boolean = false
) {
    companion object {
        val comparator: Comparator<RangeAnchoredObject> =
            compareBy({ it.startLine }, { it.startColumn }, { it.endLine }, { it.endColumn })

        internal fun comparePos(line1: Int, col1: Int, line2: Int, col2: Int): Int =
            if (line1 != line2) line1.compareTo(line2) else col1.compareTo(col2)

        internal fun hasText(item: RangeAnchoredObject): Boolean =
            comparePos(item.startLine, item.startColumn, item.endLine, item.endColumn) < 0

        internal fun effectiveEndLine(item: RangeAnchoredObject): Int =
            if (item.endColumn == 0 && item.endLine > item.startLine) item.endLine - 1 else item.endLine
    }

    private val objects = mutableListOf<T>()
    private var sorted = true
    private var indexed = true
    private var prefixMaxEndLine = IntArray(0)

    protected open fun copyItem(item: T): T = item

    val size: Int get() = objects.size

    fun isEmpty(): Boolean = objects.isEmpty()

    fun clear() {
        objects.clear()
        sorted = true
        indexed = true
        prefixMaxEndLine = IntArray(0)
    }

    fun add(item: T) {
        require(comparePos(item.startLine, item.startColumn, item.endLine, item.endColumn) <= 0) {
            "Range start must not be after its end"
        }
        if (item.pruneWhenEmpty && !hasText(item)) return
        objects.add(if (copyOnAdd) copyItem(item) else item)
        sorted = false
        indexed = false
    }

    fun addAll(items: Collection<T>) {
        if (items.isEmpty()) return
        for (item in items) add(item)
    }

    fun addAll(other: RangeAnchoredContainer<T>) {
        if (other.isEmpty()) return
        for (item in other.objects) add(item)
    }

    fun remove(item: T): Boolean {
        val removed = objects.remove(item)
        if (removed) indexed = false
        return removed
    }

    fun asList(): List<T> {
        ensureSorted()
        return Collections.unmodifiableList(objects)
    }

    fun forEach(action: (T) -> Unit) {
        ensureSorted()
        objects.forEach(action)
    }

    fun getForLine(line: Int): List<T> {
        if (objects.isEmpty()) return emptyList()
        ensureIndexed()
        val hi = upperBoundStartLine(line)
        if (hi == 0) return emptyList()
        val lo = lowerBoundPrefixMax(line, hi)
        if (lo >= hi) return emptyList()
        var result: ArrayList<T>? = null
        for (i in lo until hi) {
            val item = objects[i]
            if (effectiveEndLine(item) >= line) {
                if (result == null) result = ArrayList()
                result.add(item)
            }
        }
        return result ?: emptyList()
    }

    fun getLineNumbers(): IntArray {
        if (objects.isEmpty()) return IntArray(0)
        ensureSorted()
        var total = 0
        forEachMergedLineRange { s, e -> total += e - s + 1 }
        val result = IntArray(total)
        var out = 0
        forEachMergedLineRange { s, e ->
            for (line in s..e) result[out++] = line
        }
        return result
    }

    fun updateOnInsertion(startLine: Int, startColumn: Int, endLine: Int, endColumn: Int) {
        if (objects.isEmpty() || (startLine == endLine && startColumn == endColumn)) return
        val lineDelta = endLine - startLine
        for (item in objects) {
            val wasEmpty = !hasText(item)
            if (!wasEmpty && comparePos(item.endLine, item.endColumn, startLine, startColumn) <= 0) continue
            if (comparePos(item.startLine, item.startColumn, startLine, startColumn) >= 0) {
                if (item.startLine == startLine) {
                    item.startLine = endLine
                    item.startColumn = item.startColumn - startColumn + endColumn
                } else {
                    item.startLine += lineDelta
                }
            }
            if (wasEmpty || comparePos(item.endLine, item.endColumn, startLine, startColumn) > 0) {
                if (item.endLine == startLine) {
                    item.endLine = endLine
                    item.endColumn = item.endColumn - startColumn + endColumn
                } else {
                    item.endLine += lineDelta
                }
            }
        }
        indexed = false
    }

    fun updateOnDeletion(startLine: Int, startColumn: Int, endLine: Int, endColumn: Int) {
        if (objects.isEmpty() || (startLine == endLine && startColumn == endColumn)) return
        val lineDelta = endLine - startLine
        var write = 0
        for (i in objects.indices) {
            val item = objects[i]
            if (comparePos(item.endLine, item.endColumn, startLine, startColumn) <= 0) {
                objects[write++] = item
                continue
            }
            if (comparePos(item.startLine, item.startColumn, startLine, startColumn) > 0) {
                if (comparePos(item.startLine, item.startColumn, endLine, endColumn) <= 0) {
                    item.startLine = startLine
                    item.startColumn = startColumn
                } else if (item.startLine == endLine) {
                    item.startLine = startLine
                    item.startColumn = startColumn + (item.startColumn - endColumn)
                } else {
                    item.startLine -= lineDelta
                }
            }
            if (comparePos(item.endLine, item.endColumn, startLine, startColumn) > 0) {
                if (comparePos(item.endLine, item.endColumn, endLine, endColumn) <= 0) {
                    item.endLine = startLine
                    item.endColumn = startColumn
                } else if (item.endLine == endLine) {
                    item.endLine = startLine
                    item.endColumn = startColumn + (item.endColumn - endColumn)
                } else {
                    item.endLine -= lineDelta
                }
            }
            if (!item.pruneWhenEmpty || hasText(item)) {
                objects[write++] = item
            }
        }
        if (write < objects.size) {
            objects.subList(write, objects.size).clear()
        }
        sorted = false
        indexed = false
    }

    private fun ensureSorted() {
        if (sorted) return
        objects.sortWith(comparator)
        sorted = true
        indexed = false
    }

    private fun ensureIndexed() {
        ensureSorted()
        if (indexed && prefixMaxEndLine.size == objects.size) return
        val maxEnd = IntArray(objects.size)
        var running = Int.MIN_VALUE
        for (i in objects.indices) {
            val end = effectiveEndLine(objects[i])
            if (end > running) running = end
            maxEnd[i] = running
        }
        prefixMaxEndLine = maxEnd
        indexed = true
    }

    private fun upperBoundStartLine(line: Int): Int {
        var lo = 0
        var hi = objects.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (objects[mid].startLine <= line) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun lowerBoundPrefixMax(line: Int, limit: Int): Int {
        var lo = 0
        var hi = limit
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (prefixMaxEndLine[mid] < line) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private inline fun forEachMergedLineRange(block: (Int, Int) -> Unit) {
        var curStart = -1
        var curEnd = -1
        for (item in objects) {
            val s = item.startLine.coerceAtLeast(0)
            val e = effectiveEndLine(item)
            if (e < s) continue
            if (curStart == -1) {
                curStart = s
                curEnd = e
            } else if (s <= curEnd + 1) {
                if (e > curEnd) curEnd = e
            } else {
                block(curStart, curEnd)
                curStart = s
                curEnd = e
            }
        }
        if (curStart != -1) block(curStart, curEnd)
    }
}
