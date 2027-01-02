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

import io.github.rosemoe.sora.langs.configuration.model.CharacterPair
import io.github.rosemoe.sora.langs.configuration.model.EnterAction
import io.github.rosemoe.sora.langs.configuration.model.EnterAction.IndentAction
import io.github.rosemoe.sora.langs.configuration.model.OnEnterRule
import io.github.rosemoe.sora.langs.configuration.utils.RegExpUtils
import java.util.regex.Pattern

/**
 * On-enter support based on VS Code's onEnter behavior.
 */
class OnEnterSupport(
    brackets: List<CharacterPair>?,
    regExpRules: List<OnEnterRule>?,
) {

    private val brackets: List<ProcessedBracketPair>
    private val regExpRules: List<OnEnterRule>

    init {
        this.brackets = (brackets ?: DEFAULT_BRACKETS).map(::ProcessedBracketPair)
        this.regExpRules = regExpRules ?: emptyList()
    }

    fun onEnter(
        previousLineText: String,
        beforeEnterText: String,
        afterEnterText: String,
    ): EnterAction? {
        // (1): regexp rules
        for (rule in regExpRules) {
            if (!rule.beforeText.matchesPartially(beforeEnterText)) {
                continue
            }
            val afterTextPattern = rule.afterText
            if (afterTextPattern != null && !afterTextPattern.matchesPartially(afterEnterText)) {
                continue
            }
            val previousLinePattern = rule.previousLineText
            if (previousLinePattern != null && !previousLinePattern.matchesPartially(previousLineText)) {
                continue
            }
            return rule.action
        }

        // (2): special bracket indent-outdent
        if (beforeEnterText.isNotEmpty() && afterEnterText.isNotEmpty()) {
            for (bracket in brackets) {
                if (bracket.matchOpen(beforeEnterText) && bracket.matchClose(afterEnterText)) {
                    return EnterAction(IndentAction.IndentOutdent)
                }
            }
        }

        // (3): open bracket based logic
        if (beforeEnterText.isNotEmpty()) {
            for (bracket in brackets) {
                if (bracket.matchOpen(beforeEnterText)) {
                    return EnterAction(IndentAction.Indent)
                }
            }
        }

        return null
    }

    private class ProcessedBracketPair(charPair: CharacterPair) {
        private val openRegExp: Pattern? = createOpenBracketRegExp(charPair.open)
        private val closeRegExp: Pattern? = createCloseBracketRegExp(charPair.close)

        fun matchOpen(beforeEnterText: String): Boolean =
            openRegExp?.matcher(beforeEnterText)?.find() == true

        fun matchClose(afterEnterText: String): Boolean =
            closeRegExp?.matcher(afterEnterText)?.find() == true

        companion object {
            private val B_REGEXP: Pattern = Pattern.compile("\\B")

            private fun createOpenBracketRegExp(bracket: String): Pattern? {
                val str = StringBuilder(RegExpUtils.escapeRegExpCharacters(bracket))
                val c = str[0].toString()
                if (!B_REGEXP.matcher(c).find()) {
                    str.insert(0, "\\b")
                }
                str.append("\\s*$")
                return RegExpUtils.create(str.toString())
            }

            private fun createCloseBracketRegExp(bracket: String): Pattern? {
                val str = StringBuilder(RegExpUtils.escapeRegExpCharacters(bracket))
                val c = str[str.length - 1].toString()
                if (!B_REGEXP.matcher(c).find()) {
                    str.append("\\b")
                }
                str.insert(0, "^\\s*")
                return RegExpUtils.create(str.toString())
            }
        }
    }

    companion object {
        private val DEFAULT_BRACKETS: List<CharacterPair> = listOf(
            CharacterPair("(", ")"),
            CharacterPair("{", "}"),
            CharacterPair("[", "]"),
        )
    }
}
