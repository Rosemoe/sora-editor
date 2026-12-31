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
import io.github.rosemoe.sora.langs.configuration.model.CommentRule

/**
 * Access to the configured line and block comment tokens.
 */
class CommentSupport(private val comments: CommentRule?) {

    val lineComment: String?
        get() = comments?.lineComment

    val blockComment: CharacterPair?
        get() = comments?.blockComment
}
