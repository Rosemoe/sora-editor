/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 *
 *    Portions of this file are based on Microsoft VS Code's regular expression utilities
 *    (https://github.com/microsoft/vscode/tree/1.151.1),
 *    Copyright (c) Microsoft Corporation, licensed under the MIT License.
 */
package io.github.rosemoe.sora.langs.configuration.utils

import java.util.regex.Pattern

/**
 * Regular expression utilities.
 */
object RegExpUtils {

    /**
     * Escapes regular expression characters in a given string.
     */
    @JvmStatic
    fun escapeRegExpCharacters(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch == '-' || ch == '\\' || ch == '{' || ch == '}' || ch == '*' ||
                ch == '+' || ch == '?' || ch == '|' || ch == '^' || ch == '$' ||
                ch == '.' || ch == '[' || ch == ']' || ch == '(' || ch == ')' ||
                ch == '#'
            ) {
                sb.append('\\')
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Creates a Java [Pattern] and returns `null` if the expression is invalid.
     */
    @JvmStatic
    fun create(regex: String): Pattern? = try {
        Pattern.compile(regex)
    } catch (_: Exception) {
        null
    }
}
