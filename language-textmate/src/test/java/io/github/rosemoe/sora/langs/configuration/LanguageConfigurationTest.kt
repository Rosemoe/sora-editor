package io.github.rosemoe.sora.langs.configuration

import io.github.rosemoe.sora.langs.configuration.model.EnterAction.IndentAction
import io.github.rosemoe.sora.langs.configuration.model.LanguageConfiguration
import java.io.File
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageConfigurationTest {

    @Test
    fun parsesFullConfiguration() {
        val json = """
            {
              "comments": {
                "lineComment": "//",
                "blockComment": ["/*", "*/"]
              },
              "brackets": [["{", "}"], ["[", "]"], ["(", ")"]],
              "wordPattern": { "pattern": "\\w+", "flags": "i" },
              "autoClosingPairs": [
                ["{", "}"],
                { "open": "\"", "close": "\"", "notIn": ["string", "comment"] }
              ],
              "surroundingPairs": [
                ["(", ")"],
                { "open": "<", "close": ">" }
              ],
              "colorizedBracketPairs": [["{", "}"]],
              "autoCloseBefore": " \t.;",
              "onEnterRules": [
                {
                  "beforeText": "^\\s*//",
                  "afterText": "\\S",
                  "previousLineText": "class\\s+\\w+",
                  "action": {
                    "indent": "indent",
                    "appendText": "// ",
                    "removeText": 2
                  }
                }
              ],
              "indentationRules": {
                "increaseIndentPattern": "^\\s*\\{",
                "decreaseIndentPattern": "^\\s*\\}",
                "indentNextLinePattern": "^\\s*if",
                "unIndentedLinePattern": "^\\s*#"
              },
              "folding": {
                "offSide": true,
                "markers": {
                  "start": "^\\s*#region",
                  "end": "^\\s*#endregion"
                }
              },
              "unknownField": 123
            }
        """.trimIndent()

        val config = LanguageConfiguration.load(StringReader(json))!!
        assertEquals("//", config.comments?.lineComment)
        assertEquals("/*", config.comments?.blockComment?.open)
        assertEquals(3, config.brackets.size)
        assertEquals("{", config.brackets[0].open)
        assertEquals("\\w+", config.wordPattern)
        assertEquals(2, config.autoClosingPairs.size)
        assertEquals("{", config.autoClosingPairs[0].open)
        assertEquals(listOf("string", "comment"), config.autoClosingPairs[1].notIn)
        assertEquals(2, config.surroundingPairs.size)
        assertEquals(">", config.surroundingPairs[1].close)
        assertEquals(1, config.colorizedBracketPairs.size)
        assertEquals(" \t.;", config.autoCloseBefore)

        val rule = config.onEnterRules.single()
        assertTrue(rule.beforeText.matchesPartially("  // hello"))
        assertTrue(rule.afterText!!.matchesPartially("x"))
        assertTrue(rule.previousLineText!!.matchesPartially("class Foo"))
        assertEquals(IndentAction.Indent, rule.action.indentAction)
        assertEquals("// ", rule.action.appendText)
        assertEquals(2, rule.action.removeText)

        val indentRules = config.indentationRules!!
        assertTrue(indentRules.increaseIndentPattern.matchesFully("  {"))
        assertTrue(indentRules.decreaseIndentPattern.matchesFully("}"))
        assertTrue(indentRules.indentNextLinePattern!!.matchesFully("if"))
        assertTrue(indentRules.unIndentedLinePattern!!.matchesPartially("#pragma"))

        val folding = config.folding!!
        assertTrue(folding.offSide)
        assertEquals("^\\s*#region", folding.markersStart.pattern)
        assertEquals("^\\s*#endregion", folding.markersEnd.pattern)
    }

    @Test
    fun parsesTolerantSyntaxAndAlternateFieldForms() {
        val json = """
            {
              "comments": {
                "lineComment": { "comment": "//", "noIndent": true },
                "blockComment": ["<!--", "-->"],
              },
              "brackets": [
                ["{", "}"],
                // comment between trailing comma and closing bracket
              ],
              "wordPattern": { "pattern": "[a-zA-Z]+" },
              "onEnterRules": [
                {
                  "beforeText": { "pattern": "^\\s*//", "flags": "i" },
                  "action": { "indent": "outdent" }
                }
              ],
              "indentationRules": {
                "increaseIndentPattern": { "pattern": "^\\s*\\{" },
                "decreaseIndentPattern": "\\}"
              }
            }
        """.trimIndent()
        val config = LanguageConfiguration.load(StringReader(json))!!
        assertEquals("//", config.comments?.lineComment)
        assertTrue(config.comments!!.lineCommentNoIndent)
        assertEquals("<!--", config.comments!!.blockComment?.open)
        assertEquals(1, config.brackets.size)
        assertEquals("[a-zA-Z]+", config.wordPattern)
        assertEquals(IndentAction.Outdent, config.onEnterRules.single().action.indentAction)
        assertNotNull(config.indentationRules)
    }

    @Test
    fun dropsInvalidEntriesAndDefaultsMissingCollections() {
        val json = """
            {
              "brackets": [["{", "}"], ["bad"], ["x", "y", "z"], ["(", ")"]],
              "autoClosingPairs": [
                ["{", "}"],
                { "open": "\"", "notIn": ["string"] },
                "invalid"
              ],
              "surroundingPairs": [["(", ")"], ["bad"]],
              "colorizedBracketPairs": [["[", "]"], ["bad"]],
              "onEnterRules": [
                { "beforeText": "(", "action": { "indent": "none" } },
                { "beforeText": "^foo", "action": { "indent": "none" } },
                { "beforeText": "^bar", "action": {} }
              ],
              "indentationRules": { "increaseIndentPattern": "^\\{" },
              "folding": { "offSide": true }
            }
        """.trimIndent()
        val config = LanguageConfiguration.load(StringReader(json))!!
        assertEquals(2, config.brackets.size)
        assertEquals(1, config.autoClosingPairs.size)
        assertEquals(1, config.surroundingPairs.size)
        assertEquals(1, config.colorizedBracketPairs.size)
        assertEquals(1, config.onEnterRules.size)
        assertNull(config.indentationRules)
        assertNull(config.folding)
        assertNull(config.comments)
        assertNull(config.wordPattern)
        assertNull(config.autoCloseBefore)
    }

    @Test
    fun rejectsInvalidTopLevelInput() {
        assertNull(LanguageConfiguration.load(StringReader("null")))
        assertNull(LanguageConfiguration.load(StringReader("[]")))
        try {
            LanguageConfiguration.load(StringReader("{ invalid json"))
            throw AssertionError("Expected JSON parse exception")
        } catch (_: Exception) {
            // Expected.
        }
    }

    @Test
    fun parsesBundledLanguageConfigurations() {
        val base = listOf(
            File("../app/src/main/assets/textmate"),
            File("app/src/main/assets/textmate")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Bundled language configuration assets not found", base)
        for (language in listOf("html", "java", "javascript", "kotlin", "lua", "markdown", "python", "xml")) {
            val file = File(base, "$language/language-configuration.json")
            val config = LanguageConfiguration.load(file.reader())
            assertNotNull("Failed to parse ${file.path}", config)
        }
    }
}
