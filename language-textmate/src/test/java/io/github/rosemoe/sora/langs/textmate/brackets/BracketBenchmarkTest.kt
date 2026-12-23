package io.github.rosemoe.sora.langs.textmate.brackets

import com.sun.management.ThreadMXBean
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.SpanFactory
import io.github.rosemoe.sora.lang.styling.Spans
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.lang.styling.color.EditorColor
import io.github.rosemoe.sora.lang.styling.patching.StylePatch
import io.github.rosemoe.sora.lang.styling.patching.StylePatchesContainer
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.util.IntPair
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import org.eclipse.tm4e.core.internal.grammar.tokenattrs.StandardTokenType
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration
import org.junit.Test
import java.io.File
import java.io.FileReader
import java.lang.management.ManagementFactory
import java.util.IdentityHashMap

class BracketBenchmarkTest {

    private val threadMx = ManagementFactory.getThreadMXBean() as ThreadMXBean
    private val tid = Thread.currentThread().threadId()

    private fun buildJavaSpans(content: Content): Spans {
        val builder = MappedSpans.Builder(content.lineCount)
        var inBlockComment = false
        for (line in 0 until content.lineCount) {
            val text = content.getLineString(line)
            var i = 0
            var curStart = 0
            var curType = if (inBlockComment) StandardTokenType.Comment else StandardTokenType.Other
            var added = 0
            fun emit(col: Int, type: Int) {
                val span = SpanFactory.obtainNoExt(col, TextStyle.makeStyle(0))
                span.extra = type
                builder.add(line, span)
                added++
            }
            while (i < text.length) {
                if (inBlockComment) {
                    val end = text.indexOf("*/", i)
                    if (end < 0) {
                        i = text.length
                    } else {
                        emit(curStart, StandardTokenType.Comment)
                        i = end + 2
                        inBlockComment = false
                        curStart = i
                        curType = StandardTokenType.Other
                    }
                } else {
                    val c = text[i]
                    if (c == '/' && i + 1 < text.length && text[i + 1] == '/') {
                        if (i > curStart) emit(curStart, curType)
                        emit(i, StandardTokenType.Comment)
                        curStart = text.length
                        break
                    } else if (c == '/' && i + 1 < text.length && text[i + 1] == '*') {
                        if (i > curStart) emit(curStart, curType)
                        curStart = i
                        inBlockComment = true
                        curType = StandardTokenType.Comment
                        i += 2
                    } else if (c == '"' || c == '\'') {
                        val quote = c
                        if (i > curStart) emit(curStart, curType)
                        val strStart = i
                        i++
                        while (i < text.length) {
                            if (text[i] == '\\') {
                                i += 2
                            } else if (text[i] == quote) {
                                i++
                                break
                            } else {
                                i++
                            }
                        }
                        emit(strStart, StandardTokenType.String)
                        curStart = i
                        curType = StandardTokenType.Other
                    } else {
                        i++
                    }
                }
            }
            if (curStart < text.length || added == 0) {
                emit(curStart, curType)
            }
        }
        builder.determine(content.lineCount - 1)
        return builder.build()
    }

    private data class TreeStats(
        var uniqueList: Int = 0,
        var uniqueListWithMissing: Int = 0,
        var uniquePair: Int = 0,
        var uniquePairWithMissing: Int = 0,
        var uniqueText: Int = 0,
        var uniqueUnexpected: Int = 0,
        var uniqueToken: Int = 0,
        var totalRefs: Int = 0,
        var maxDepth: Int = 0,
        var list2: Int = 0,
        var list3: Int = 0
    )

    private fun inspectTree(root: BracketNode): TreeStats {
        val seen = IdentityHashMap<BracketNode, Boolean>()
        val stats = TreeStats()
        fun walk(node: BracketNode, depth: Int) {
            stats.totalRefs++
            if (depth > stats.maxDepth) stats.maxDepth = depth
            if (seen.put(node, true) != null) return
            when (node) {
                is ListNode -> {
                    stats.uniqueList++
                    if (node.missingOpeners != 0L) stats.uniqueListWithMissing++
                    if (node.c2 == null) stats.list2++ else stats.list3++
                    walk(node.c0, depth + 1)
                    walk(node.c1, depth + 1)
                    node.c2?.let { walk(it, depth + 1) }
                }
                is PairNode -> {
                    stats.uniquePair++
                    if (node.missingOpeners != 0L) stats.uniquePairWithMissing++
                    walk(node.open, depth + 1)
                    node.body?.let { walk(it, depth + 1) }
                    node.close?.let { walk(it, depth + 1) }
                }
                is TextNode -> stats.uniqueText++
                is UnexpectedNode -> {
                    stats.uniqueUnexpected++
                    walk(node.token, depth + 1)
                }
                is BracketToken -> stats.uniqueToken++
            }
        }
        walk(root, 0)
        return stats
    }

    @Test
    fun benchmarkViewJava() {
        val rootDir = File("..").canonicalFile
        val sampleFile = File(rootDir, "app/src/main/assets/samples/big_sample.txt")
        val langCfgFile = File(rootDir, "app/src/main/assets/textmate/java/language-configuration.json")
        require(sampleFile.exists()) { "Missing $sampleFile" }
        require(langCfgFile.exists()) { "Missing $langCfgFile" }

        val source = sampleFile.readText()
        val content = Content(source)
        val spans = buildJavaSpans(content)
        val config = requireNotNull(LanguageConfiguration.load(FileReader(langCfgFile)))

        println("=== View.java Benchmark ===")
        println("Lines: ${content.lineCount}, Chars: ${content.length}")

        // 1. Cold full parse
        val provider = TextMateBracketsProvider(config)
        val alloc0 = threadMx.getThreadAllocatedBytes(tid)
        val cpu0 = threadMx.getCurrentThreadCpuTime()
        val t0 = System.nanoTime()
        provider.update(content, spans, content.documentVersion, -1L, -1L, -1L, 0, content.lineCount - 1)
        val coldMs = (System.nanoTime() - t0) / 1e6
        val coldCpuMs = (threadMx.getCurrentThreadCpuTime() - cpu0) / 1e6
        val coldAllocKB = (threadMx.getThreadAllocatedBytes(tid) - alloc0) / 1024.0
        println("Cold Full Parse: wall=%.2f ms, cpu=%.2f ms, alloc=%.1f KB".format(coldMs, coldCpuMs, coldAllocKB))

        // Inspect AST tree memory (reflect root)
        val snapField = TextMateBracketsProvider::class.java.getDeclaredField("snapshot").apply { isAccessible = true }
        val snap = snapField.get(provider)!!
        val rootField = snap.javaClass.getDeclaredField("root").apply { isAccessible = true }
        val root = rootField.get(snap) as BracketNode
        val stats = inspectTree(root)
        val seenText = IdentityHashMap<TextNode, Boolean>()
        var textLine0 = 0
        var textLine1to4Col0to31 = 0
        var textLine1to4ColOther = 0
        var textLineGt4 = 0
        fun walkText(n: BracketNode) {
            when (n) {
                is ListNode -> { walkText(n.c0); walkText(n.c1); n.c2?.let { walkText(it) } }
                is PairNode -> { n.body?.let { walkText(it) } }
                is TextNode -> if (seenText.put(n, true) == null) {
                    val l = offsetLine(n.length)
                    val c = offsetColumn(n.length)
                    when {
                        l == 0 -> textLine0++
                        l in 1..4 && c in 0..31 -> textLine1to4Col0to31++
                        l in 1..4 -> textLine1to4ColOther++
                        else -> textLineGt4++
                    }
                }
                else -> Unit
            }
        }
        walkText(root)
        println("Unique TextNode breakdown: line0=$textLine0, line1..4&col0..31=$textLine1to4Col0to31, line1..4&col>31=$textLine1to4ColOther, line>4=$textLineGt4")
        // ART 64-bit compressed oops (8B header on ART, 4B refs, 8B alignment):
        // ListNode: 8(hdr) + 1(heightByte) + 3(pad) + 4(c0) + 4(c1) + 4(c2) + 8(length) = 32 B (+8 if ListWithMissingNode)
        // PairNode: 8(hdr) + 4(open) + 4(body) + 4(close) + 4(pad) + 8(length) = 32 B (+8 if PairWithMissingNode)
        // TextNode: 8(hdr) + 8(length) = 16 B
        // UnexpectedNode: 8(hdr) + 4(token) + 4(pad) = 16 B
        val estArtBytes = stats.uniqueList * 32L + stats.uniqueListWithMissing * 8L +
            stats.uniquePair * 32L + stats.uniquePairWithMissing * 8L +
            stats.uniqueText * 16L + stats.uniqueUnexpected * 16L
        println("AST Nodes: list=${stats.uniqueList} (2-ary=${stats.list2}, 3-ary=${stats.list3}), pair=${stats.uniquePair}, text=${stats.uniqueText}, unexpected=${stats.uniqueUnexpected}, tokens=${stats.uniqueToken}, maxDepth=${stats.maxDepth}")
        println("Estimated ART Retained Tree Size: %.1f KB (%.2f MB)".format(estArtBytes / 1024.0, estArtBytes / (1024.0 * 1024.0)))

        // 2. Warm full parse (5x)
        repeat(3) {
            val p = TextMateBracketsProvider(config)
            p.update(content, spans, content.documentVersion, -1L, -1L, -1L, 0, content.lineCount - 1)
        }
        val warmTimes = DoubleArray(5)
        var warmAllocTotal = 0L
        var warmCpuTotal = 0L
        for (i in warmTimes.indices) {
            val p = TextMateBracketsProvider(config)
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val c0 = threadMx.getCurrentThreadCpuTime()
            val s0 = System.nanoTime()
            p.update(content, spans, content.documentVersion, -1L, -1L, -1L, 0, content.lineCount - 1)
            warmTimes[i] = (System.nanoTime() - s0) / 1e6
            warmCpuTotal += threadMx.getCurrentThreadCpuTime() - c0
            warmAllocTotal += threadMx.getThreadAllocatedBytes(tid) - a0
        }
        warmTimes.sort()
        println("Warm Full Parse (median of 5): wall=%.2f ms, avgCpu=%.2f ms, avgAlloc=%.1f KB".format(
            warmTimes[2], warmCpuTotal / 5.0 / 1e6, warmAllocTotal / 5.0 / 1024.0
        ))

        // 3. Tokenizer-only vs Parser breakdown
        val tokensField = TextMateBracketsProvider::class.java.getDeclaredField("tokens").apply { isAccessible = true }
        val tokens = tokensField.get(provider) as BracketTokens
        val tokA0 = threadMx.getThreadAllocatedBytes(tid)
        val tokT0 = System.nanoTime()
        var tokCount = 0
        var textTokCount = 0
        BracketTokenizer(content, spans, tokens).use { tokenizer ->
            while (true) {
                val n = tokenizer.read() ?: break
                if (n is BracketToken) tokCount++ else textTokCount++
            }
        }
        val tokMs = (System.nanoTime() - tokT0) / 1e6
        val tokAllocKB = (threadMx.getThreadAllocatedBytes(tid) - tokA0) / 1024.0
        println("Tokenizer-only scan: wall=%.2f ms, alloc=%.1f KB, bracketTokens=$tokCount, textTokens=$textTokCount".format(tokMs, tokAllocKB))

        // 4. Incremental edits (insert/delete single char & '{' / '}' at top, middle, bottom)
        val editLines = intArrayOf(100, 15000, 34000)
        for (editLine in editLines) {
            val editContent = Content(source)
            val editSpans = buildJavaSpans(editContent)
            val p = TextMateBracketsProvider(config)
            p.update(editContent, editSpans, editContent.documentVersion, -1L, -1L, -1L, 0, editContent.lineCount - 1)

            // Warmup 10 edits
            repeat(10) {
                val col = editContent.getColumnCount(editLine)
                editContent.insert(editLine, col, "{")
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), editLine, editLine)
                editContent.delete(editLine, col, editLine, col + 1)
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), IntPair.pack(editLine, col), editLine, editLine)
            }

            val iters = 50
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val c0 = threadMx.getCurrentThreadCpuTime()
            val s0 = System.nanoTime()
            repeat(iters) {
                val col = editContent.getColumnCount(editLine)
                editContent.insert(editLine, col, "{")
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), editLine, editLine)
                editContent.delete(editLine, col, editLine, col + 1)
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), IntPair.pack(editLine, col), editLine, editLine)
            }
            val totalEdits = iters * 2
            val perEditUs = (System.nanoTime() - s0) / 1e3 / totalEdits
            val perCpuUs = (threadMx.getCurrentThreadCpuTime() - c0) / 1e3 / totalEdits
            val perAllocKB = (threadMx.getThreadAllocatedBytes(tid) - a0) / 1024.0 / totalEdits
            println("Incremental '{' edit @line $editLine: wall=%.1f us, cpu=%.1f us, alloc=%.1f KB".format(perEditUs, perCpuUs, perAllocKB))
        }

        // 5. Incremental plain-text edit (no bracket added/removed)
        run {
            val editLine = 15000
            val editContent = Content(source)
            val editSpans = buildJavaSpans(editContent)
            val p = TextMateBracketsProvider(config)
            p.update(editContent, editSpans, editContent.documentVersion, -1L, -1L, -1L, 0, editContent.lineCount - 1)
            val iters = 100
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val s0 = System.nanoTime()
            repeat(iters) {
                val col = editContent.getColumnCount(editLine)
                editContent.insert(editLine, col, "a")
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), editLine, editLine)
                editContent.delete(editLine, col, editLine, col + 1)
                p.update(editContent, editSpans, editContent.documentVersion, IntPair.pack(editLine, col), IntPair.pack(editLine, col + 1), IntPair.pack(editLine, col), editLine, editLine)
            }
            val totalEdits = iters * 2
            println("Incremental 'a' edit @line $editLine: wall=%.1f us, alloc=%.1f KB".format(
                (System.nanoTime() - s0) / 1e3 / totalEdits,
                (threadMx.getThreadAllocatedBytes(tid) - a0) / 1024.0 / totalEdits
            ))
        }

        // 6. Viewport scroll query (140-line window across 500 positions)
        run {
            var count = 0
            val iters = 500
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val s0 = System.nanoTime()
            for (i in 0 until iters) {
                val start = (i * 67) % (content.lineCount - 150)
                provider.forEachColorizedBracket(content, start, start + 140) { _, _, _, _, _ -> count++ }
            }
            println("Viewport query (140 lines, 500x): avgWall=%.1f us, avgAlloc=%.1f B, avgBrackets=%.1f".format(
                (System.nanoTime() - s0) / 1e3 / iters,
                (threadMx.getThreadAllocatedBytes(tid) - a0).toDouble() / iters,
                count.toDouble() / iters
            ))
        }

        // 7. Viewport + StylePatchesContainer rebuild (what BracketHighlighter does on scroll)
        run {
            val colors = listOf(
                EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_1),
                EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_2),
                EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_3),
                EditorColor(EditorColorScheme.BRACKET_HIGHLIGHTING_FOREGROUND_4)
            )
            val iters = 500
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val s0 = System.nanoTime()
            var totalPatches = 0
            for (i in 0 until iters) {
                val start = (i * 67) % (content.lineCount - 150)
                val container = StylePatchesContainer(false)
                provider.forEachColorizedBracket(content, start, start + 140) { sl, sc, el, ec, lvl ->
                    if (lvl >= 0) {
                        container.add(StylePatch(sl, sc, el, ec, overrideForeground = colors[lvl % colors.size]))
                        totalPatches++
                    }
                }
            }
            println("Viewport + StylePatchesContainer (140 lines, 500x): avgWall=%.1f us, avgAlloc=%.1f KB, avgPatches=%.1f".format(
                (System.nanoTime() - s0) / 1e3 / iters,
                (threadMx.getThreadAllocatedBytes(tid) - a0) / 1024.0 / iters,
                totalPatches.toDouble() / iters
            ))
        }

        // 8. getPairedBracketAt (1000x across file)
        run {
            val iters = 1000
            var hits = 0
            val a0 = threadMx.getThreadAllocatedBytes(tid)
            val s0 = System.nanoTime()
            for (i in 0 until iters) {
                val idx = (i * 1399) % content.length
                if (provider.getPairedBracketAt(content, idx) != null) hits++
            }
            println("getPairedBracketAt (1000x): avgWall=%.2f us, avgAlloc=%.1f B, hits=$hits".format(
                (System.nanoTime() - s0) / 1e3 / iters,
                (threadMx.getThreadAllocatedBytes(tid) - a0).toDouble() / iters
            ))
        }
    }
}
