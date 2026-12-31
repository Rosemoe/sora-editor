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
 * Describes what to do when pressing Enter.
 */
open class EnterAction @JvmOverloads constructor(
    @JvmField val indentAction: IndentAction,
    @JvmField var appendText: String? = null,
    @JvmField val removeText: Int? = null,
) {

    @Suppress("EnumEntryName")
    enum class IndentAction {
        /** Insert a new line and copy the previous line's indentation. */
        None,

        /** Insert a new line and indent once relative to the previous line. */
        Indent,

        /** Insert two new lines: an indented one and one at the same indentation level. */
        IndentOutdent,

        /** Insert a new line and outdent once relative to the previous line. */
        Outdent;

        companion object {
            @JvmStatic
            fun get(value: String?): IndentAction = when (value) {
                "indent" -> Indent
                "indentOutdent" -> IndentOutdent
                "outdent" -> Outdent
                else -> None
            }
        }
    }

    override fun toString(): String =
        "EnterAction{indentAction=$indentAction, appendText=$appendText, removeText=$removeText}"
}
