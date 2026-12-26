/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *     This library is free software; you can redistribute it and/or
 *     modify it under the terms of the GNU Lesser General Public
 *     License as published by the Free Software Foundation; either
 *     version 2.1 of the License, or (at your option) any later version.
 *
 *     This library is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 *     Lesser General Public License for more details.
 *
 *     You should have received a copy of the GNU Lesser General Public
 *     License along with this library; if not, write to the Free Software
 *     Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 *     USA
 *
 *     Please contact Rosemoe by email 2073412493@qq.com if you need
 *     additional information or have any questions
 */
package io.github.rosemoe.sora.langs.textmate.utils

import dev.textmate.regex.MatchResult
import dev.textmate.regex.OnigScanner
import io.github.rosemoe.sora.langs.textmate.onig.TextMateOnigLib

class OnigRegExp @JvmOverloads constructor(
    private val rawPattern: String,
    ignoreCase: Boolean = false
) {

    private val scanner: OnigScanner = TextMateOnigLib.getInstance().createOnigScanner(
        listOf(if (ignoreCase) "(?i)$rawPattern" else rawPattern)
    )

    fun search(text: String): MatchResult? = search(text, 0)

    fun search(text: String, startPosition: Int): MatchResult? =
        scanner.findNextMatchSync(TextMateOnigLib.getInstance().createOnigString(text), startPosition)

    fun pattern(): String = rawPattern
}
