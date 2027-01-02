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
 * Describes indentation rules for a language.
 */
open class IndentationRules(
    @JvmField val decreaseIndentPattern: RegExPattern,
    @JvmField val increaseIndentPattern: RegExPattern,
    @JvmField val indentNextLinePattern: RegExPattern?,
    @JvmField val unIndentedLinePattern: RegExPattern?,
)
