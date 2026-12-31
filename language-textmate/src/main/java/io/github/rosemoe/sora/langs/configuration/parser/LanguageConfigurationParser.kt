/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
 *
 *    SPDX-License-Identifier: LGPL-2.1-or-later
 *
 *    Portions of this file are based on Microsoft VS Code's language configuration
 *    parsing behavior (https://github.com/microsoft/vscode/tree/1.151.1),
 *    Copyright (c) Microsoft Corporation, licensed under the MIT License.
 */
package io.github.rosemoe.sora.langs.configuration.parser

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import io.github.rosemoe.sora.langs.configuration.model.AutoClosingPair
import io.github.rosemoe.sora.langs.configuration.model.AutoClosingPairConditional
import io.github.rosemoe.sora.langs.configuration.model.CharacterPair
import io.github.rosemoe.sora.langs.configuration.model.CommentRule
import io.github.rosemoe.sora.langs.configuration.model.EnterAction
import io.github.rosemoe.sora.langs.configuration.model.FoldingRules
import io.github.rosemoe.sora.langs.configuration.model.IndentationRules
import io.github.rosemoe.sora.langs.configuration.model.LanguageConfiguration
import io.github.rosemoe.sora.langs.configuration.model.OnEnterRule
import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import java.io.StringReader

/**
 * Parses VS Code `language-configuration.json` documents with the historical
 * sora/tm4e compatibility tolerances.
 */
internal object LanguageConfigurationParser {

    private val TRAILING_COMMA_PATTERN =
        Regex("(,)(\\s*\\n(\\s*//.*\\n)*\\s*[\\]}])")

    fun parse(jsonString: String): LanguageConfiguration? {
        val jsonReader = JsonReader(StringReader(removeTrailingCommas(jsonString))).apply {
            strictness = Strictness.LENIENT
        }
        val root = JsonParser.parseReader(jsonReader)
        if (root == null || !root.isJsonObject) {
            return null
        }

        val obj = root.asJsonObject
        return LanguageConfiguration().apply {
            comments = parseCommentRule(obj.get("comments"))
            brackets = parseArray(obj.get("brackets")).mapNotNull(::parseCharacterPair)
            wordPattern = parseWordPattern(obj.get("wordPattern"))
            indentationRules = parseIndentationRules(obj.get("indentationRules"))
            onEnterRules = parseArray(obj.get("onEnterRules")).mapNotNull(::parseOnEnterRule)
            autoClosingPairs = parseArray(obj.get("autoClosingPairs"))
                .mapNotNull(::parseAutoClosingPair)
            surroundingPairs = parseArray(obj.get("surroundingPairs"))
                .mapNotNull(::parseSurroundingPair)
            colorizedBracketPairs = parseArray(obj.get("colorizedBracketPairs"))
                .mapNotNull(::parseCharacterPair)
            autoCloseBefore = parseString(obj.get("autoCloseBefore"))
            folding = parseFoldingRules(obj.get("folding"))
        }
    }

    private fun removeTrailingCommas(jsonString: String): String =
        TRAILING_COMMA_PATTERN.replace(jsonString, "\$2")

    private fun parseArray(element: JsonElement?): List<JsonElement> {
        if (element == null || element.isJsonNull || !element.isJsonArray) {
            return emptyList()
        }
        return element.asJsonArray.toList()
    }

    private fun parseString(element: JsonElement?): String? {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) {
            return null
        }
        return try {
            element.asString
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBoolean(element: JsonElement?): Boolean? {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) {
            return null
        }
        return try {
            element.asBoolean
        } catch (_: Exception) {
            null
        }
    }

    private fun parseInteger(element: JsonElement?): Int? {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) {
            return null
        }
        return try {
            element.asInt
        } catch (_: Exception) {
            null
        }
    }

    private fun parsePattern(element: JsonElement?): RegExPattern? {
        if (element == null || element.isJsonNull) {
            return null
        }
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            val pattern = parseString(obj.get("pattern")) ?: return null
            return RegExPattern.ofNullable(pattern, parseString(obj.get("flags")))
        }
        return RegExPattern.ofNullable(parseString(element), null)
    }

    private fun parseCharacterPair(element: JsonElement): CharacterPair? {
        if (!element.isJsonArray) {
            return null
        }
        val pair = parsePairElements(element) ?: return null
        return CharacterPair(pair.first, pair.second)
    }

    private fun parsePairElements(element: JsonElement): Pair<String, String>? {
        if (element.isJsonArray) {
            val pair = element.asJsonArray
            if (pair.size() != 2) {
                return null
            }
            val open = parseString(pair[0]) ?: return null
            val close = parseString(pair[1]) ?: return null
            return open to close
        }
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            val open = parseString(obj.get("open")) ?: return null
            val close = parseString(obj.get("close")) ?: return null
            return open to close
        }
        return null
    }

    private fun parseAutoClosingPair(element: JsonElement): AutoClosingPairConditional? {
        val pair = parsePairElements(element) ?: return null
        val notIn = ArrayList<String>(2)
        if (element.isJsonObject) {
            val notInElement = element.asJsonObject.get("notIn")
            if (notInElement != null && notInElement.isJsonArray) {
                for (item in notInElement.asJsonArray) {
                    parseString(item)?.let(notIn::add)
                }
            }
        }
        return AutoClosingPairConditional(pair.first, pair.second, notIn)
    }

    private fun parseSurroundingPair(element: JsonElement): AutoClosingPair? {
        val pair = parsePairElements(element) ?: return null
        return AutoClosingPair(pair.first, pair.second)
    }

    private fun parseCommentRule(element: JsonElement?): CommentRule? {
        if (element == null || element.isJsonNull || !element.isJsonObject) {
            return null
        }
        val obj = element.asJsonObject
        val lineCommentElement = obj.get("lineComment")
        val lineComment: String?
        val lineCommentNoIndent: Boolean
        if (lineCommentElement != null && lineCommentElement.isJsonObject) {
            val lineCommentObj = lineCommentElement.asJsonObject
            lineComment = parseString(lineCommentObj.get("comment"))
            lineCommentNoIndent = parseBoolean(lineCommentObj.get("noIndent")) ?: false
        } else {
            lineComment = parseString(lineCommentElement)
            lineCommentNoIndent = false
        }

        val blockComment = parseBlockComment(obj.get("blockComment"))
        return if (lineComment == null && blockComment == null) {
            null
        } else {
            CommentRule(lineComment, blockComment, lineCommentNoIndent)
        }
    }

    private fun parseBlockComment(element: JsonElement?): CharacterPair? {
        if (element == null || !element.isJsonArray) {
            return null
        }
        val array = element.asJsonArray
        if (array.size() != 2) {
            return null
        }
        val start = parseString(array[0]) ?: return null
        val end = parseString(array[1]) ?: return null
        return CharacterPair(start, end)
    }

    private fun parseWordPattern(element: JsonElement?): String? {
        if (element == null || element.isJsonNull) {
            return null
        }
        if (element.isJsonObject) {
            return parseString(element.asJsonObject.get("pattern"))
        }
        return parseString(element)
    }

    private fun parseOnEnterRule(element: JsonElement): OnEnterRule? {
        if (!element.isJsonObject) {
            return null
        }
        val obj = element.asJsonObject
        val beforeText = parsePattern(obj.get("beforeText")) ?: return null
        val actionObj = obj.get("action")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return null
        val indentActionString = parseString(actionObj.get("indent")) ?: return null
        return OnEnterRule(
            beforeText,
            parsePattern(obj.get("afterText")),
            parsePattern(obj.get("previousLineText")),
            EnterAction(
                EnterAction.IndentAction.get(indentActionString),
                parseString(actionObj.get("appendText")),
                parseInteger(actionObj.get("removeText"))
            )
        )
    }

    private fun parseIndentationRules(element: JsonElement?): IndentationRules? {
        if (element == null || element.isJsonNull || !element.isJsonObject) {
            return null
        }
        val obj = element.asJsonObject
        val decrease = parsePattern(obj.get("decreaseIndentPattern")) ?: return null
        val increase = parsePattern(obj.get("increaseIndentPattern")) ?: return null
        return IndentationRules(
            decrease,
            increase,
            parsePattern(obj.get("indentNextLinePattern")),
            parsePattern(obj.get("unIndentedLinePattern"))
        )
    }

    private fun parseFoldingRules(element: JsonElement?): FoldingRules? {
        if (element == null || element.isJsonNull || !element.isJsonObject) {
            return null
        }
        val obj = element.asJsonObject
        val markers = obj.get("markers")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return null
        val start = parsePattern(markers.get("start")) ?: return null
        val end = parsePattern(markers.get("end")) ?: return null
        return FoldingRules(parseBoolean(obj.get("offSide")) ?: false, start, end)
    }
}
