/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 *
 *    Portions of this file are based on Microsoft VS Code's language configuration
 *    implementation (https://github.com/microsoft/vscode/tree/1.151.1),
 *    Copyright (c) Microsoft Corporation, licensed under the MIT License.
 */
package io.github.rosemoe.sora.langs.configuration.model

import io.github.rosemoe.sora.langs.configuration.regex.JavaRegexProvider
import io.github.rosemoe.sora.langs.configuration.regex.RegexProvider

/**
 * A compiled language configuration regular expression.
 *
 * The actual engine is abstracted behind [RegexProvider]. By default a Java
 * [java.util.regex.Pattern] implementation is used. Modules such as
 * `language-textmate` may register an Oniguruma-backed fallback provider.
 */
abstract class RegExPattern {

    abstract val pattern: String

    abstract fun matchesFully(text: String): Boolean

    abstract fun matchesPartially(text: String): Boolean

    override fun toString(): String = pattern

    companion object {
        @Volatile
        private var fallbackProvider: RegexProvider? = null

        /**
         * Registers an optional fallback provider used when the Java regex engine
         * cannot compile a pattern. Pass `null` to remove the fallback.
         */
        @JvmStatic
        fun setFallbackProvider(provider: RegexProvider?) {
            fallbackProvider = provider
        }

        @JvmStatic
        fun getFallbackProvider(): RegexProvider? = fallbackProvider

        /**
         * @throws IllegalArgumentException if the pattern cannot be compiled by
         * any available provider.
         */
        @JvmStatic
        fun of(pattern: String): RegExPattern = of(pattern, null)

        /**
         * @throws IllegalArgumentException if the pattern cannot be compiled by
         * any available provider.
         */
        @JvmStatic
        fun of(pattern: String, flags: String?): RegExPattern {
            var lastError: Exception? = null
            try {
                return JavaRegexProvider.compile(pattern, flags)
            } catch (e: Exception) {
                lastError = e
            }

            val fallback = fallbackProvider
            if (fallback != null) {
                try {
                    fallback.compile(pattern, flags)?.let { return it }
                } catch (e: Exception) {
                    lastError = e
                }
            }

            throw IllegalArgumentException(
                "Invalid regular expression: pattern=$pattern, flags=$flags",
                lastError
            )
        }

        @JvmStatic
        fun ofNullable(pattern: String?): RegExPattern? = ofNullable(pattern, null)

        @JvmStatic
        fun ofNullable(pattern: String?, flags: String?): RegExPattern? {
            if (pattern == null) {
                return null
            }
            return try {
                of(pattern, flags)
            } catch (_: Exception) {
                null
            }
        }
    }
}
