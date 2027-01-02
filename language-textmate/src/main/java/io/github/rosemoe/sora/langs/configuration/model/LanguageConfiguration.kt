/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 *
 *    Portions of this file are based on Microsoft VS Code's language configuration
 *    model (https://github.com/microsoft/vscode/tree/1.151.1),
 *    Copyright (c) Microsoft Corporation, licensed under the MIT License.
 */
package io.github.rosemoe.sora.langs.configuration.model

import io.github.rosemoe.sora.langs.configuration.parser.LanguageConfigurationParser
import java.io.BufferedReader
import java.io.Reader

/**
 * Language configuration contract for editor features such as comments,
 * auto-closing pairs, indentation and folding rules.
 *
 * See: https://code.visualstudio.com/api/language-extensions/language-configuration-guide
 */
class LanguageConfiguration {

    var comments: CommentRule? = null
        internal set

    var brackets: List<CharacterPair> = emptyList()
        internal set

    var wordPattern: String? = null
        internal set

    var indentationRules: IndentationRules? = null
        internal set

    var onEnterRules: List<OnEnterRule> = emptyList()
        internal set

    var autoClosingPairs: List<AutoClosingPairConditional> = emptyList()
        internal set

    var surroundingPairs: List<AutoClosingPair> = emptyList()
        internal set

    var colorizedBracketPairs: List<CharacterPair> = emptyList()
        internal set

    var autoCloseBefore: String? = null
        internal set

    var folding: FoldingRules? = null
        internal set

    companion object {
        /**
         * Loads a VS Code `language-configuration.json` style document.
         */
        @JvmStatic
        fun load(reader: Reader): LanguageConfiguration? {
            val json = BufferedReader(reader).readLines().joinToString("\n")
            return LanguageConfigurationParser.parse(json)
        }
    }
}
