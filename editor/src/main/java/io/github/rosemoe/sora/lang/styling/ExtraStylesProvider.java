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
package io.github.rosemoe.sora.lang.styling;

import androidx.annotation.NonNull;
import java.util.List;
import io.github.rosemoe.sora.lang.styling.line.LineAnchorStyle;
import io.github.rosemoe.sora.lang.styling.line.LineSideIcon;

/**
 * Provider for extra styles that are not language specific.
 *
 * @author KonerDev
 */
@FunctionalInterface
public interface ExtraStylesProvider {

    /**
     * Get extra styles for the given line.
     *
     * @param line The 0-indexed line number.
     * @param styles The list to add extra styles to.
     */
    void getExtraStyles(int line, @NonNull List<LineAnchorStyle> styles);

    /**
     * Whether this provider supplies {@link LineSideIcon}s.
     * If true, the editor will reserve margin space in the text region offset for side hint icons.
     *
     * @return true if this provider provides side hint icons, false otherwise.
     */
    default boolean providesSideHintIcons() {
        return false;
    }

}
