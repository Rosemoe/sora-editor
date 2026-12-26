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
package io.github.rosemoe.sora.langs.textmate.registry.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import dev.textmate.theme.Theme;
import dev.textmate.theme.ThemeReader;
import io.github.rosemoe.sora.langs.textmate.registry.IThemeSource;
import io.github.rosemoe.sora.langs.textmate.utils.StringUtils;

public class ThemeModel {

    public static final ThemeModel EMPTY = new ThemeModel("EMPTY");
    private IThemeSource themeSource;

    private JsonObject rawTheme;

    private Theme theme;

    private String name;

    private boolean isDark;

    public ThemeModel(IThemeSource themeSource) {
        this.themeSource = themeSource;
        this.name = StringUtils.getFileNameWithoutExtension(themeSource.getFilePath());
    }

    public ThemeModel(IThemeSource themeSource, String name) {
        this.themeSource = themeSource;
        this.name = name;
    }

    private ThemeModel(String name) {
        themeSource = null;
        rawTheme = null;
        this.name = name;
        theme = ThemeReader.INSTANCE.readTheme(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)));
    }

    public void setDark(boolean dark) {
        isDark = dark;
    }

    public boolean isDark() {
        return isDark;
    }

    public void load() throws Exception {
        if (themeSource.getContentType() != IThemeSource.ContentType.JSON) {
            throw new IllegalArgumentException("Only JSON TextMate themes are supported, got "
                    + themeSource.getContentType() + " for " + themeSource.getFilePath());
        }
        final String json;
        try (Reader reader = themeSource.getReader()) {
            final var builder = new StringBuilder();
            final var buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                if (count > 0) {
                    builder.append(buffer, 0, count);
                }
            }
            json = builder.toString();
        }
        final var element = JsonParser.parseString(json);
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Invalid theme JSON in " + themeSource.getFilePath());
        }
        rawTheme = element.getAsJsonObject();
        theme = ThemeReader.INSTANCE.readTheme(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Deprecated
    public void load(List<String> colorMap) throws Exception {
        load();
    }

    public boolean isLoaded() {
        return theme != null;
    }

    @Nullable
    public IThemeSource getThemeSource() {
        return themeSource;
    }

    @Nullable
    public JsonObject getRawTheme() {
        return rawTheme;
    }

    public Theme getTheme() {
        return theme;
    }

    public String getName() {
        return name;
    }
}
