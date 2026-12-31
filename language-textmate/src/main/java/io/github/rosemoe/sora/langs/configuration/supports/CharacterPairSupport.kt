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

import io.github.rosemoe.sora.langs.configuration.model.AutoClosingPair
import io.github.rosemoe.sora.langs.configuration.model.AutoClosingPairConditional
import io.github.rosemoe.sora.langs.configuration.model.LanguageConfiguration

/**
 * Character pair support for auto-closing and surrounding pairs.
 */
class CharacterPairSupport(config: LanguageConfiguration) {

    @JvmField
    val autoClosingPairs: List<AutoClosingPairConditional>

    @JvmField
    val surroundingPairs: List<AutoClosingPair>

    @JvmField
    val autoCloseBefore: String

    init {
        val configuredAutoClosingPairs = config.autoClosingPairs
        autoClosingPairs = if (configuredAutoClosingPairs.isNotEmpty()) {
            configuredAutoClosingPairs
        } else {
            val brackets = config.brackets
            if (brackets.isNotEmpty()) {
                brackets.map { bracket ->
                    AutoClosingPairConditional(bracket.open, bracket.close, ArrayList())
                }
            } else {
                emptyList()
            }
        }

        autoCloseBefore = config.autoCloseBefore
            ?: DEFAULT_AUTOCLOSE_BEFORE_LANGUAGE_DEFINED

        val configuredSurroundingPairs = config.surroundingPairs
        surroundingPairs = if (configuredSurroundingPairs.isNotEmpty()) {
            configuredSurroundingPairs
        } else {
            autoClosingPairs
        }
    }

    /**
     * Finds the auto-closing pair matching the newly typed character and the text before it.
     */
    fun getAutoClosingPair(
        text: String,
        offset: Int,
        newCharacter: String,
    ): AutoClosingPairConditional? {
        if (newCharacter.isEmpty()) {
            return null
        }
        for (autoClosingPair in autoClosingPairs) {
            val opening = autoClosingPair.open
            if (!opening.endsWith(newCharacter)) {
                continue
            }
            if (opening.length > 1) {
                val offsetPrefix = text.substring(0, offset)
                if (!offsetPrefix.endsWith(opening.substring(0, opening.length - 1))) {
                    continue
                }
            }
            return autoClosingPair
        }
        return null
    }

    companion object {
        @JvmField
        val DEFAULT_AUTOCLOSE_BEFORE_LANGUAGE_DEFINED: String = ";:.,=}])> \r\n\t"

        @JvmField
        val DEFAULT_AUTOCLOSE_BEFORE_WHITESPACE: String = " \r\n\t"
    }
}
