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
 * A pair of opening and closing characters, such as a pair of brackets.
 */
open class CharacterPair(
    @JvmField val open: String,
    @JvmField val close: String,
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as CharacterPair
        return open == other.open && close == other.close
    }

    override fun hashCode(): Int = 31 * open.hashCode() + close.hashCode()

    override fun toString(): String =
        "${javaClass.simpleName}{open=$open, close=$close}"
}
