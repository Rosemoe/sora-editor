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
 * An auto-closing pair carrying optional token type restrictions.
 *
 * [notIn] is mutable because sora's symbol pair integration marks surrounding
 * pairs in place when combining surrounding and auto-closing pairs.
 */
class AutoClosingPairConditional @JvmOverloads constructor(
    open: String,
    close: String,
    @JvmField val notIn: MutableList<String> = ArrayList(),
) : AutoClosingPair(open, close) {

    override fun toString(): String =
        "AutoClosingPairConditional{open=$open, close=$close, notIn=$notIn}"
}
