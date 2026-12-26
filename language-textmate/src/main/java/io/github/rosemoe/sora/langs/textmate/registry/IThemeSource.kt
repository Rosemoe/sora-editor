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
package io.github.rosemoe.sora.langs.textmate.registry

import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.io.StringReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Only JSON themes are supported by the underlying TextMate engine.
 */
interface IThemeSource {

    enum class ContentType {
        JSON,
        YAML,
        XML
    }

    val filePath: String

    val contentType: ContentType
        get() = guessFileFormat(filePath)

    @Throws(IOException::class)
    fun getReader(): Reader

    companion object {
        private fun guessFileFormat(fileName: String): ContentType {
            val extension = fileName.substring(fileName.lastIndexOf('.') + 1).trim().lowercase()
            return when (extension) {
                "json" -> ContentType.JSON
                "yaml", "yaml-tmtheme", "yml" -> ContentType.YAML
                "plist", "tmtheme", "xml" -> ContentType.XML
                else -> throw IllegalArgumentException("Unsupported file type: $fileName")
            }
        }

        @JvmStatic
        fun fromInputStream(stream: InputStream, fileName: String, charset: Charset?): IThemeSource {
            val resolvedType = guessFileFormat(fileName)
            val content = try {
                stream.reader(charset ?: StandardCharsets.UTF_8).use { it.readText() }
            } catch (e: Exception) {
                throw RuntimeException(e)
            }
            return object : IThemeSource {
                override val filePath: String = fileName
                override val contentType: ContentType = resolvedType
                override fun getReader(): Reader = StringReader(content)
            }
        }

        @JvmStatic
        fun fromFile(file: File): IThemeSource = fromFile(file, null, null)

        @JvmStatic
        fun fromFile(file: File, contentType: ContentType?, charset: Charset?): IThemeSource {
            val path = file.path
            val resolvedType = contentType ?: guessFileFormat(path)
            val resolvedCharset = charset ?: StandardCharsets.UTF_8
            return object : IThemeSource {
                override val filePath: String = path
                override val contentType: ContentType = resolvedType
                override fun getReader(): Reader =
                    BufferedReader(InputStreamReader(FileInputStream(file), resolvedCharset))
            }
        }

        @JvmStatic
        fun fromResource(clazz: Class<*>, resourceName: String): IThemeSource =
            fromResource(clazz, resourceName, null, null)

        @JvmStatic
        fun fromResource(
            clazz: Class<*>,
            resourceName: String,
            contentType: ContentType?,
            charset: Charset?
        ): IThemeSource {
            val resolvedType = contentType ?: guessFileFormat(resourceName)
            val resolvedCharset = charset ?: StandardCharsets.UTF_8
            return object : IThemeSource {
                override val filePath: String = resourceName
                override val contentType: ContentType = resolvedType
                override fun getReader(): Reader {
                    val stream = clazz.getResourceAsStream(resourceName)
                        ?: throw IllegalArgumentException("Resource not found: $resourceName")
                    return BufferedReader(InputStreamReader(stream, resolvedCharset))
                }
            }
        }

        @JvmStatic
        fun fromString(contentType: ContentType, content: String): IThemeSource {
            return object : IThemeSource {
                override val filePath: String = "string.${contentType.name.lowercase()}"
                override val contentType: ContentType = contentType
                override fun getReader(): Reader = StringReader(content)
            }
        }
    }
}
