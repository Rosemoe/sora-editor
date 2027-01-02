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
package io.github.rosemoe.sora.langs.configuration.supports

import io.github.rosemoe.sora.langs.configuration.model.IndentationRules

/**
 * Indentation rule checks.
 */
class IndentRulesSupport(private val indentationRules: IndentationRules) {

    object IndentConsts {
        const val INCREASE_MASK = 0b00000001
        const val DECREASE_MASK = 0b00000010
        const val INDENT_NEXTLINE_MASK = 0b00000100
        const val UNINDENT_MASK = 0b00001000
    }

    fun shouldIncrease(text: String): Boolean =
        indentationRules.increaseIndentPattern.matchesPartially(text)

    fun shouldDecrease(text: String): Boolean =
        indentationRules.decreaseIndentPattern.matchesPartially(text)

    fun shouldIndentNextLine(text: String): Boolean =
        indentationRules.indentNextLinePattern?.matchesPartially(text) == true

    fun shouldIgnore(text: String): Boolean =
        indentationRules.unIndentedLinePattern?.matchesPartially(text) == true

    fun getIndentMetadata(text: String): Int {
        var ret = 0
        if (shouldIncrease(text)) {
            ret += IndentConsts.INCREASE_MASK
        }
        if (shouldDecrease(text)) {
            ret += IndentConsts.DECREASE_MASK
        }
        if (shouldIndentNextLine(text)) {
            ret += IndentConsts.INDENT_NEXTLINE_MASK
        }
        if (shouldIgnore(text)) {
            ret += IndentConsts.UNINDENT_MASK
        }
        return ret
    }
}
