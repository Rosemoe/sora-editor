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

/**
 * Describes how comments for a language work.
 */
class CommentRule @JvmOverloads constructor(
    @JvmField val lineComment: String?,
    @JvmField val blockComment: CharacterPair?,
    @JvmField val lineCommentNoIndent: Boolean = false,
) {

    override fun toString(): String =
        "CommentRule{lineComment=$lineComment, blockComment=$blockComment, lineCommentNoIndent=$lineCommentNoIndent}"
}
