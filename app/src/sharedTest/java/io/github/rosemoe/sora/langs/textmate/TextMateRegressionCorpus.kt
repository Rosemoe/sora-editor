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

data class RegressionSnippet(
    val name: String,
    val scope: String,
    val code: String,
)

private fun c(text: String) = text.trimIndent()
    .replace("«", "\"\"\"")
    .replace('§', '$')
    .trim('\n')

object TextMateRegressionCorpus {

    val snippets = listOf(
        RegressionSnippet(
            "java",
            "source.java",
            c("""
                package com.example.demo;

                import java.util.*;
                import java.util.function.Function;

                /** Javadoc with {@link List} and <b>bold</b>. */
                @SuppressWarnings("unchecked")
                public sealed class Demo<T extends Comparable<T>> permits Impl {
                    private static final String TEXT = «
                            multiline "text"
                            line two
                            «;
                    // comment with unicode 😀 and <tag>
                    /* block comment
                       still comment */
                    public Optional<T> pick(List<T> items, int n) {
                        return items.stream()
                                .filter(x -> x != null && x.hashCode() != 0)
                                .sorted(Comparator.reverseOrder())
                                .limit(Math.max(0, n))
                                .findFirst();
                    }
                    @Override
                    public String toString() {
                        return "Demo{" + "value=" + 0x1f + ", octal=\077, bin=" + 0b1010;
                    }
                    // #region folding
                    void region() {
                        if (true) {
                            System.out.println("nested");
                        }
                    }
                    // #endregion
                }
            """)
        ),
        RegressionSnippet(
            "kotlin",
            "source.kotlin",
            c("""
                package demo
                import kotlin.math.PI

                /**
                 * Doc [Demo]
                 */
                @Deprecated("old")
                data class Demo(val name: String = "§{name.uppercase()}", val count: Int = 0x2A)

                // comment with 😀 and unicode
                /* block
                   comment */
                fun main() {
                    val values = listOf(1, 2, 3).map { it * 2 }
                    val raw = «
                        raw §value
                        { not template }
                    «.trimIndent()
                    when (val x = values.firstOrNull()) {
                        null -> println("none")
                        in 1..10 -> println("small §x")
                        else -> println("other")
                    }
                    // #region demo
                    if (true) {
                        fun local(a: Int, b: Int = 2): Int = a + b
                        println(local(1))
                    }
                    // #endregion
                }
            """)
        ),
        RegressionSnippet(
            "python",
            "source.python",
            c("""
                #!/usr/bin/env python3
                # -*- coding: utf-8 -*-
                from dataclasses import dataclass
                from typing import Optional, List

                @dataclass
                class Demo:
                    name: str = "demo"
                    count: int = 0

                    def greet(self, values: Optional[List[int]] = None) -> str:
                        «Docstring with 'quotes' and unicode 😀.«
                        items = values or [1, 2, 3]
                        total = sum(x * 2 for x in items if x > 0)
                        text = f"total={total:03d} name={self.name!r}"
                        raw = r"\d+\s*"
                        if total > 10:
                            return text + raw
                        elif total == 0:
                            return "zero"
                        else:
                            return "small"
            """)
        ),
        RegressionSnippet(
            "xml",
            "text.xml",
            c("""
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE note SYSTEM "note.dtd">
                <!-- comment with 😀 -->
                <note xmlns:x="http://example.com/x" id="1">
                    <![CDATA[ raw <content> & stuff ]]>
                    <to x:attr='single'>Tove</to>
                    <body>
                        Text &amp; more
                    </body>
                </note>
            """)
        ),
        RegressionSnippet(
            "html",
            "text.html.basic",
            c("""
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <title>Demo &amp; Test</title>
                  <style>
                    body { color: #123456; margin: 0; }
                  </style>
                </head>
                <body>
                  <!-- comment 😀 -->
                  <div id="app" class='main' data-value="a > b">
                    <a href="https://example.com/?a=1&b=2">link</a>
                  </div>
                  <script>
                    const name = "world";
                    function greet(n) {
                      return `hello §{n}`;
                    }
                    console.log(greet(name));
                  </script>
                </body>
                </html>
            """)
        ),
        RegressionSnippet(
            "javascript",
            "source.js",
            c("""
                import { readFile } from "node:fs/promises";

                /** JSDoc @param {string} name */
                export class Demo {
                  #count = 0;
                  static VALUE = 42;

                  constructor(name = "demo") {
                    this.name = name;
                    this.pattern = /^[a-z]+\d*§/gi;
                  }

                  async greet(items = []) {
                    const mapped = items.map((x) => x * 2);
                    const text = `hello §{this.name}, count=§{mapped.length}`;
                    // comment 😀
                    if (this.#count > 0) {
                      return text.replace(/foo/g, "bar");
                    }
                    return `§{text} §{'nested'}`;
                  }
                }
            """)
        ),
        RegressionSnippet(
            "markdown",
            "text.html.markdown",
            c("""
                # Heading One

                Some *emphasis*, **strong**, ~~strike~~, `inline code`, and [link](https://example.com).

                > Quote with **bold**
                > second line

                - item one
                - item two
                  - nested

                1. first
                2. second

                ```js
                const value = 42;
                function demo() {
                  return `value=§{value}`;
                }
                ```

                ```kotlin
                fun main() = println("hi")
                ```

                ```python
                def f(x):
                    return x + 1
                ```

                ```java
                class A { int x = 1; }
                ```

                | Col A | Col B |
                | ----- | ----- |
                | 1     | 2     |

                ![alt](image.png)

                ---
            """)
        ),
        RegressionSnippet(
            "javascript-unicode",
            "source.js",
            c("""
                const emoji = "😀🚀👨‍👩‍👧‍👦"; // surrogate pairs + ZWJ
                const 中文 = "你好世界";
                function f() { return emoji.length + 中文.length; }
                // 𐐀 Gothic letter, math 𝕏
            """)
        ),
        RegressionSnippet(
            "kotlin-unicode",
            "source.kotlin",
            c("""
                // 中文注释 😀 𐐀 𝕏
                val text = "a😀b"
                val mixed = "😀" + "中文" + text.length
            """)
        ),
        RegressionSnippet(
            "java-unicode",
            "source.java",
            c("""
                class Unicode {
                    // 中文注释 😀 𐐀 𝕏
                    String value = "a😀b";
                    int length = "😀".length();
                }
            """)
        ),
    )
}
