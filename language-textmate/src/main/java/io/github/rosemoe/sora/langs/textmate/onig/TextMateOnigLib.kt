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
package io.github.rosemoe.sora.langs.textmate.onig

import dev.textmate.regex.IOnigLib
import dev.textmate.regex.JoniOnigLib
import dev.textmate.regex.OnigScanner
import dev.textmate.regex.OnigString
import io.github.rosemoe.oniguruma.OnigNative
import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import io.github.rosemoe.sora.langs.textmate.utils.OnigRegexProvider

class TextMateOnigLib private constructor() : IOnigLib {

    private val joniLib = JoniOnigLib()

    override fun createOnigScanner(patterns: List<String>): OnigScanner =
        if (useNative) NativeOnigScanner(patterns) else joniLib.createOnigScanner(patterns)

    override fun createOnigString(str: String): OnigString = OnigString(str)

    companion object {
        private val NATIVE_AVAILABLE = checkNativeAvailable()

        @Volatile
        private var useNative = NATIVE_AVAILABLE

        private val INSTANCE = TextMateOnigLib()

        init {
            RegExPattern.setFallbackProvider(OnigRegexProvider)
        }

        private fun checkNativeAvailable(): Boolean {
            return try {
                OnigNative.releaseRegex(0L)
                true
            } catch (_: Throwable) {
                false
            }
        }

        @JvmStatic
        fun getInstance(): TextMateOnigLib = INSTANCE

        @JvmStatic
        fun isNativeAvailable(): Boolean = NATIVE_AVAILABLE

        @JvmStatic
        fun isUseNativeOniguruma(): Boolean = useNative

        @JvmStatic
        fun setUseNativeOniguruma(useNativeOniguruma: Boolean) {
            if (!NATIVE_AVAILABLE) {
                throw IllegalStateException("native oniguruma is not available")
            }
            useNative = useNativeOniguruma
        }
    }
}
