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
 * Full enter action carrying the resulting indentation.
 */
class CompleteEnterAction(
    indentAction: IndentAction,
    appendText: String?,
    removeText: Int?,
    @JvmField val indentation: String,
) : EnterAction(indentAction, appendText, removeText) {

    override fun toString(): String =
        "CompleteEnterAction{indentAction=$indentAction, appendText=$appendText, removeText=$removeText, indentation=$indentation}"
}
