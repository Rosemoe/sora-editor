/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 */
package io.github.rosemoe.sora.langs.textmate.utils

import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import io.github.rosemoe.sora.langs.configuration.regex.RegexProvider

/**
 * Optional Oniguruma/Joni fallback for language configuration patterns that
 * Java's regular expression engine cannot compile.
 */
object OnigRegexProvider : RegexProvider {

    override fun compile(pattern: String, flags: String?): RegExPattern? {
        val regex = OnigRegExp(pattern, flags?.contains('i') == true)
        return object : RegExPattern() {
            override val pattern: String = pattern

            override fun matchesFully(text: String): Boolean {
                val result = regex.search(text) ?: return false
                if (result.captureIndices.isEmpty()) {
                    return false
                }
                val full = result.captureIndices[0]
                return full.start == 0 && full.end == text.length
            }

            override fun matchesPartially(text: String): Boolean =
                regex.search(text) != null
        }
    }
}
