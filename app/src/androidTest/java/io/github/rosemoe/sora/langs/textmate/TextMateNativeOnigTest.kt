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
package io.github.rosemoe.sora.langs.textmate

import android.content.res.AssetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.textmate.regex.MatchResult
import io.github.rosemoe.sora.langs.textmate.onig.TextMateOnigLib
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class TextMateNativeOnigTest {

    @Before
    fun requireNative() {
        assertTrue(
            "Native oniguruma is not available on this device",
            TextMateOnigLib.isNativeAvailable()
        )
        TextMateOnigLib.setUseNativeOniguruma(true)
        assertTrue(TextMateOnigLib.isUseNativeOniguruma())
    }

    @Test
    fun nativeOnigScannerMatchesJoni() {
        val lib = TextMateOnigLib.getInstance()
        val cases = listOf(
            ScanCase(listOf("\\b(fun|val|var)\\b"), "fun main() { val x = 1 }", 0),
            ScanCase(listOf("\"(?:[^\"\\\\]|\\\\.)*\""), "val s = \"a😀b\"", 0),
            ScanCase(listOf("a+", "ab+"), "xxaaab", 0),
            ScanCase(listOf("a+", "ab+"), "xxaaab", 2),
            ScanCase(listOf("(a)?(b)"), "b", 0),
            ScanCase(listOf("😀(x)?"), "😀x 中文 😀", 0),
            ScanCase(listOf("(😀)(中文)?"), "a😀中文b", 0),
            ScanCase(listOf("^\\w+"), "one\ntwo", 0),
            ScanCase(listOf("^\\w+"), "one\ntwo", 4),
            ScanCase(listOf("\\G\\w+"), "abc def", 0),
            ScanCase(listOf("\\G\\w+"), "abc def", 4),
            ScanCase(listOf("(?i)hello"), "say HeLLo", 0),
            ScanCase(listOf("café", "中文"), "un café 中文", 0),
            ScanCase(listOf("foo"), "bar", 0),
        )
        for (case in cases) {
            compareNativeAndJoni(lib, case)
        }

        // Native scanner must not reuse cached matches across different strings.
        TextMateOnigLib.setUseNativeOniguruma(true)
        val scanner = lib.createOnigScanner(listOf("foo"))
        val first = scanner.findNextMatchSync(lib.createOnigString("foo"), 0)
        assertNotNull(first)
        assertNull(scanner.findNextMatchSync(lib.createOnigString("bar"), 0))
        assertEquals(first, scanner.findNextMatchSync(lib.createOnigString("foo"), 0))
    }

    private fun compareNativeAndJoni(lib: TextMateOnigLib, case: ScanCase) {
        fun scan(useNative: Boolean): MatchResult? {
            TextMateOnigLib.setUseNativeOniguruma(useNative)
            val scanner = lib.createOnigScanner(case.patterns)
            val string = lib.createOnigString(case.text)
            val first = scanner.findNextMatchSync(string, case.start)
            val second = scanner.findNextMatchSync(string, case.start)
            assertEquals(
                "Repeated scan differs (native=$useNative, patterns=${case.patterns}, text=${case.text}, start=${case.start})",
                first,
                second
            )
            return first
        }
        val native = scan(true)
        val joni = scan(false)
        TextMateOnigLib.setUseNativeOniguruma(true)
        assertEquals(
            "Native/Joni mismatch for patterns=${case.patterns}, text=${case.text}, start=${case.start}",
            joni,
            native
        )
    }

    @Test
    fun nativeOnigPipelineMatchesJvmGolden() {
        val themeRegistry = TextMateSnapshot.prepare(
            InstrumentationRegistry.getInstrumentation().targetContext.assets
        )
        val snapshot = TextMateSnapshot.capture(themeRegistry)
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        assertEquals(
            readAsset(testAssets, "textmate/kotlin-textmate-golden.txt"),
            snapshot.rendered
        )
        assertEquals(
            readAsset(testAssets, "textmate/tm4e-structural-golden.txt"),
            snapshot.structural
        )
    }

    @Test
    fun nativeOnigHandlesConcurrentAndRepeatedTokenization() {
        val themeRegistry = TextMateSnapshot.prepare(
            InstrumentationRegistry.getInstrumentation().targetContext.assets
        )
        themeRegistry.setTheme("quietlight")

        val executor = Executors.newFixedThreadPool(4)
        val failures = CopyOnWriteArrayList<Throwable>()
        try {
            val tasks = (0 until 4).map { worker ->
                executor.submit {
                    try {
                        val scope = if (worker % 2 == 0) "source.kotlin" else "source.java"
                        val language = TextMateLanguage.create(scope, false)
                        val analyzer = language.analyzeManager as TextMateAnalyzer
                        try {
                            repeat(15) {
                                var state: MyState? = null
                                val lines = if (scope == "source.kotlin") {
                                    listOf(
                                        "package demo",
                                        "fun main() {",
                                        "    val text = \"hello 😀\"",
                                        "    println(text)",
                                        "}"
                                    )
                                } else {
                                    listOf(
                                        "package demo;",
                                        "class Demo {",
                                        "    String value = \"hello 😀\";",
                                        "    int length = value.length();",
                                        "}"
                                    )
                                }
                                for ((lineIndex, line) in lines.withIndex()) {
                                    val result = analyzer.tokenizeLine(line, state, lineIndex)
                                    state = result.state
                                    assertTrue(result.spans.isNotEmpty())
                                }
                            }
                        } finally {
                            analyzer.destroy()
                        }
                    } catch (t: Throwable) {
                        failures.add(t)
                    }
                }
            }
            tasks.forEach { it.get(60, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
        assertTrue("Concurrent tokenization failed: $failures", failures.isEmpty())
    }

    private data class ScanCase(val patterns: List<String>, val text: String, val start: Int)

    private fun readAsset(assets: AssetManager, path: String): String =
        assets.open(path).bufferedReader().use { it.readText() }
}
