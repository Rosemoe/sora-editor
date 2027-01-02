/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 */
package io.github.rosemoe.sora.langs.configuration.regex

import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * Abstraction for compiling language configuration regular expressions.
 *
 * The configuration package always tries [JavaRegexProvider] first and can use an
 * optional fallback provider (for example an Oniguruma backed implementation)
 * when Java's regular expression engine cannot compile a pattern.
 */
interface RegexProvider {
    /**
     * @return a compiled pattern, or `null` if this provider cannot compile it.
     * @throws Exception if the pattern is invalid or unsupported by this provider.
     */
    @Throws(Exception::class)
    fun compile(pattern: String, flags: String?): RegExPattern?
}

/**
 * Default regular expression provider backed by [java.util.regex.Pattern].
 */
object JavaRegexProvider : RegexProvider {

    override fun compile(pattern: String, flags: String?): RegExPattern {
        var javaFlags = 0
        if (flags != null) {
            for (flag in flags) {
                when (flag) {
                    'i' -> javaFlags = javaFlags or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
                    'm' -> javaFlags = javaFlags or Pattern.MULTILINE
                    's' -> javaFlags = javaFlags or Pattern.DOTALL
                    // Single-match only flags or flags whose semantics are already
                    // provided by Java's engine are accepted but not mapped directly.
                    'g', 'y', 'd', 'u' -> Unit
                    else -> throw PatternSyntaxException(
                        "Unsupported regular expression flag: $flag",
                        pattern,
                        -1
                    )
                }
            }
        }

        val compiled = Pattern.compile(pattern, javaFlags)
        return object : RegExPattern() {
            override val pattern: String = pattern
            override fun matchesFully(text: String): Boolean = compiled.matcher(text).matches()
            override fun matchesPartially(text: String): Boolean = compiled.matcher(text).find()
        }
    }
}
