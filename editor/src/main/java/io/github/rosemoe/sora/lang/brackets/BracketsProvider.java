/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2024  Rosemoe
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
package io.github.rosemoe.sora.lang.brackets;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.rosemoe.sora.text.Content;

/**
 * Interface for providing paired brackets
 *
 * @author Rosemoe
 */
public interface BracketsProvider {

    /**
     * Level reported to {@link BracketConsumer} for unmatched opening or closing brackets.
     */
    int UNEXPECTED_LEVEL = -1;

    /**
     * Get left and right brackets position in text
     *
     * @param text  The text in editor
     * @param index Index of cursor in text
     * @return Paired positions or null if not matched
     */
    @Nullable
    PairedBracket getPairedBracketAt(@NonNull Content text, int index);

    /**
     * Whether this provider currently holds bracket data matching the revision of {@code text}.
     */
    default boolean isReadyFor(@NonNull Content text) {
        return true;
    }

    /**
     * Emit colorized brackets overlapping lines {@code [startLine, endLine]} (inclusive).
     */
    default void forEachColorizedBracket(
            @NonNull Content text,
            int startLine,
            int endLine,
            @NonNull BracketConsumer consumer
    ) {
    }

    @FunctionalInterface
    interface BracketConsumer {
        void accept(int startLine, int startColumn, int endLine, int endColumn, int level);
    }

}
