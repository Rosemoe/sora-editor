/*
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
 */
package io.github.rosemoe.sora.lang.analysis

import android.os.Bundle
import com.google.common.truth.Truth.assertThat
import io.github.rosemoe.sora.lang.styling.CodeBlock
import io.github.rosemoe.sora.lang.styling.Span
import io.github.rosemoe.sora.lang.styling.SpanFactory
import io.github.rosemoe.sora.lang.styling.Spans
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.text.ContentReference
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class AsyncIncrementalAnalyzeManagerTest {

    private class PlainTextAnalyzer : AsyncIncrementalAnalyzeManager<Int, Span>() {
        override fun getInitialState() = 0

        override fun stateEquals(state: Int?, another: Int?) = state == another

        override fun tokenizeLine(line: CharSequence, state: Int, lineIndex: Int) =
            IncrementalAnalyzeManager.LineTokenizeResult<Int, Span>(0, null, mutableListOf(SpanFactory.obtain(0, 0L)))

        override fun generateSpansForLine(tokens: IncrementalAnalyzeManager.LineTokenizeResult<Int, Span>): List<Span> =
            tokens.spans

        override fun computeBlocks(text: Content, delegate: CodeBlockAnalyzeDelegate): List<CodeBlock> = emptyList()
    }

    /**
     * TextMateAnalyzer.tokenizeLine is synchronized on the manager, so the analysis thread holds this
     * monitor for as long as a line takes to tokenize. An edit, which arrives on the UI thread, must
     * not have to wait for it.
     */
    @Test
    fun `edits do not wait for the manager's monitor`() {
        val manager = PlainTextAnalyzer()
        manager.reset(ContentReference(Content("first\nsecond")), Bundle())

        val held = CountDownLatch(1)
        val release = CountDownLatch(1)
        val tokenizer = thread {
            synchronized(manager) {
                held.countDown()
                release.await()
            }
        }
        held.await()

        val edited = CountDownLatch(1)
        val editor = thread {
            manager.insert(CharPosition(0, 5, 5), CharPosition(0, 6, 6), "!")
            manager.delete(CharPosition(0, 5, 5), CharPosition(0, 6, 6), "!")
            manager.rerun()
            edited.countDown()
        }

        try {
            assertThat(edited.await(2, TimeUnit.SECONDS)).isTrue()
        } finally {
            release.countDown()
            tokenizer.join()
            editor.join()
            manager.destroy()
        }
    }

    private class BraceDepthAnalyzer(
        private val sleepPerLineMs: Long = 0L
    ) : AsyncIncrementalAnalyzeManager<Int, Span>() {

        val enableDelay = AtomicBoolean(false)
        val versionLatches = ConcurrentHashMap<Long, CountDownLatch>()
        val lastSpans = AtomicReference<Spans?>(null)
        val blocksLatch = AtomicReference<CountDownLatch?>(null)

        override fun getInitialState() = 0

        override fun stateEquals(state: Int?, another: Int?) = state == another

        override fun tokenizeLine(line: CharSequence, state: Int, lineIndex: Int): IncrementalAnalyzeManager.LineTokenizeResult<Int, Span> {
            if (enableDelay.get() && sleepPerLineMs > 0L) {
                try {
                    Thread.sleep(sleepPerLineMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            var depth = state
            for (i in 0 until line.length) {
                when (line[i]) {
                    '{' -> depth++
                    '}' -> depth--
                }
            }
            val span = SpanFactory.obtainNoExt(0, 0L)
            span.extra = depth
            return IncrementalAnalyzeManager.LineTokenizeResult(depth, null, mutableListOf(span))
        }

        override fun generateSpansForLine(tokens: IncrementalAnalyzeManager.LineTokenizeResult<Int, Span>): List<Span> =
            tokens.spans

        override fun computeBlocks(text: Content, delegate: CodeBlockAnalyzeDelegate): List<CodeBlock> {
            if (delegate.isNotCancelled()) {
                blocksLatch.get()?.countDown()
            }
            return emptyList()
        }

        override fun onAnalysisComplete(
            text: Content,
            spans: Spans,
            documentVersion: Long,
            editStart: Long,
            editOldEnd: Long,
            editNewEnd: Long,
            updatedStartLine: Int,
            updatedEndLine: Int
        ) {
            lastSpans.set(spans)
            versionLatches[documentVersion]?.countDown()
        }
    }

    private fun expectedDepths(content: Content): IntArray {
        val result = IntArray(content.lineCount)
        var depth = 0
        for (i in 0 until content.lineCount) {
            val line = content.getLine(i)
            for (j in 0 until line.length) {
                when (line[j]) {
                    '{' -> depth++
                    '}' -> depth--
                }
            }
            result[i] = depth
        }
        return result
    }

    private fun assertSpansMatchContent(content: Content, spans: Spans) {
        val expected = expectedDepths(content)
        assertThat(spans.lineCount).isEqualTo(content.lineCount)
        val reader = spans.read()
        try {
            for (i in 0 until content.lineCount) {
                reader.moveToLine(i)
                assertThat(reader.getSpanAt(0).extra).isEqualTo(expected[i])
            }
        } finally {
            reader.moveToLine(-1)
        }
    }

    @Test
    fun `propagating edit yields immediately to newer edit and converges cleanly`() {
        val lines = buildString {
            append("class A {\n")
            for (i in 1..400) {
                if (i == 10) append("  void m() { } // target\n")
                else append("  int x$i = $i;\n")
            }
            append("}")
        }
        val content = Content(lines)
        val manager = BraceDepthAnalyzer(sleepPerLineMs = 2L)
        val initLatch = CountDownLatch(1)
        manager.versionLatches[content.documentVersion] = initLatch
        manager.reset(ContentReference(content), Bundle())
        try {
            assertThat(initLatch.await(5, TimeUnit.SECONDS)).isTrue()
            manager.enableDelay.set(true)

            // Edit #1: delete '}' on line 10 -> state shifts across all ~390 remaining lines (~780ms if unyielding)
            val closeCol = content.getLineString(10).indexOf('}')
            val startPos = content.indexer.getCharPosition(10, closeCol)
            val endPos = content.indexer.getCharPosition(10, closeCol + 1)
            content.delete(10, closeCol, 10, closeCol + 1)
            val v1 = content.documentVersion
            val v1Latch = CountDownLatch(1)
            manager.versionLatches[v1] = v1Latch
            val t1 = System.nanoTime()
            manager.delete(startPos, endPos, "}")
            assertThat(v1Latch.await(400, TimeUnit.MILLISECONDS)).isTrue()
            val v1Ms = (System.nanoTime() - t1) / 1_000_000

            // Edit #2 arrives immediately while Edit #1's background propagation is still mid-file
            content.insert(10, closeCol, "}")
            val v2 = content.documentVersion
            val v2Latch = CountDownLatch(1)
            val finalBlocks = CountDownLatch(1)
            manager.versionLatches[v2] = v2Latch
            manager.blocksLatch.set(finalBlocks)
            val t2 = System.nanoTime()
            manager.insert(
                content.indexer.getCharPosition(10, closeCol),
                content.indexer.getCharPosition(10, closeCol + 1),
                "}"
            )
            assertThat(v2Latch.await(400, TimeUnit.MILLISECONDS)).isTrue()
            val v2Ms = (System.nanoTime() - t2) / 1_000_000

            assertThat(v1Ms).isLessThan(400L)
            assertThat(v2Ms).isLessThan(400L)
            assertThat(finalBlocks.await(5, TimeUnit.SECONDS)).isTrue()
            assertSpansMatchContent(content, manager.lastSpans.get()!!)
        } finally {
            manager.destroy()
        }
    }

    @Test
    fun `yielding across multi-line insert and delete preserves full-file state consistency`() {
        val lines = buildString {
            append("class B {\n")
            for (i in 1..250) {
                append("  int v$i = $i;\n")
            }
            append("}")
        }
        val content = Content(lines)
        val manager = BraceDepthAnalyzer(sleepPerLineMs = 1L)
        val initLatch = CountDownLatch(1)
        manager.versionLatches[content.documentVersion] = initLatch
        manager.reset(ContentReference(content), Bundle())
        try {
            assertThat(initLatch.await(5, TimeUnit.SECONDS)).isTrue()
            manager.enableDelay.set(true)

            // 1. Insert '{' at line 5 (forces background propagation past line 69)
            content.insert(5, 0, "{")
            manager.insert(content.indexer.getCharPosition(5, 0), content.indexer.getCharPosition(5, 1), "{")

            // 2. Multi-line insert before pendingLine
            val inserted = "{\n  int extra1;\n  int extra2;\n"
            val insStart = content.indexer.getCharPosition(20, 0)
            content.insert(20, 0, inserted)
            val insEnd = content.indexer.getCharPosition(23, 0)
            manager.insert(insStart, insEnd, inserted)

            // 3. Multi-line delete around/across the pending boundary
            val delStart = content.indexer.getCharPosition(60, 0)
            val delEnd = content.indexer.getCharPosition(80, 0)
            val deleted = content.subContent(60, 0, 80, 0).toString()
            content.delete(60, 0, 80, 0)
            manager.delete(delStart, delEnd, deleted)

            // 4. Edit below pendingLine that also shifts state
            val finalBlocks = CountDownLatch(1)
            manager.blocksLatch.set(finalBlocks)
            content.insert(150, 0, "}")
            manager.insert(content.indexer.getCharPosition(150, 0), content.indexer.getCharPosition(150, 1), "}")

            // Wait for background resumption to finish completely
            assertThat(finalBlocks.await(10, TimeUnit.SECONDS)).isTrue()
            assertSpansMatchContent(content, manager.lastSpans.get()!!)
        } finally {
            manager.destroy()
        }
    }
}
