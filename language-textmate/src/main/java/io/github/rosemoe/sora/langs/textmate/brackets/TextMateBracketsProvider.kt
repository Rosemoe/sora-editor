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
import io.github.rosemoe.sora.lang.styling.Spans
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.util.IntPair
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration

class TextMateBracketsProvider(
    configuration: LanguageConfiguration
) : BracketsProvider {

    private class Snapshot(val root: BracketNode, val version: Long, val textLength: Int)

    private val tokens = BracketTokens(configuration)

    @Volatile
    private var snapshot: Snapshot? = null

    val isSupported: Boolean
        get() = !tokens.isEmpty

    fun clear() {
        snapshot = null
    }

    fun update(
        content: Content,
        spans: Spans,
        documentVersion: Long,
        editStart: Long,
        editOldEnd: Long,
        editNewEnd: Long,
        updatedStartLine: Int,
        updatedEndLine: Int
    ) {
        if (!isSupported || content.lineCount == 0) return
        val prev = snapshot?.root
        val edit = if (prev != null && editStart >= 0L) {
            val start = toOffset(editStart)
            val oldEnd = toOffset(editOldEnd)
            val newEnd = toOffset(editNewEnd)
            val maxLine = content.lineCount - 1
            val sLine = updatedStartLine.coerceIn(0, maxLine)
            val eLine = updatedEndLine.coerceIn(sLine, maxLine)
            val updStart = packOffset(sLine, 0)
            val updEnd = packOffset(eLine, content.getColumnCount(eLine))
            val combStart = minOf(start, updStart)
            val combNewEnd = maxOf(newEnd, updEnd)
            val combOldEnd = if (combNewEnd == newEnd) {
                oldEnd
            } else {
                addOffset(oldEnd, diffOffset(newEnd, combNewEnd))
            }
            BracketEdit(combStart, combOldEnd, combNewEnd)
        } else {
            null
        }
        BracketTokenizer(content, spans, tokens).use { tokenizer ->
            val root = BracketParser(tokenizer, tokens, prev, edit).parse()
            snapshot = Snapshot(root, documentVersion, content.length)
        }
    }

    override fun isReadyFor(text: Content): Boolean = currentRoot(text) != null

    override fun getPairedBracketAt(text: Content, index: Int): PairedBracket? {
        if (index !in 0..text.length) return null
        val root = currentRoot(text) ?: return null
        val pos = text.indexer.getCharPosition(index)
        return root.findPairedBracketAt(text, packOffset(pos.line, pos.column))
    }

    override fun forEachColorizedBracket(
        text: Content,
        startLine: Int,
        endLine: Int,
        consumer: BracketsProvider.BracketConsumer
    ) {
        val root = currentRoot(text) ?: return
        val lineCount = text.lineCount
        if (lineCount == 0) return
        val sLine = startLine.coerceIn(0, lineCount - 1)
        val eLine = endLine.coerceIn(sLine, lineCount - 1)
        root.forEachColorizedInRange(
            packOffset(sLine, 0),
            packOffset(eLine, text.getColumnCount(eLine)),
            consumer
        )
    }

    private fun currentRoot(text: Content): BracketNode? =
        snapshot?.takeIf { it.version == text.documentVersion && it.textLength == text.length }?.root

    private fun toOffset(packed: Long): Long =
        packOffset(IntPair.getFirst(packed), IntPair.getSecond(packed))
}
