package io.github.rosemoe.sora.langs.configuration

import io.github.rosemoe.sora.langs.configuration.model.CharacterPair
import io.github.rosemoe.sora.langs.configuration.model.EnterAction
import io.github.rosemoe.sora.langs.configuration.model.EnterAction.IndentAction
import io.github.rosemoe.sora.langs.configuration.model.IndentationRules
import io.github.rosemoe.sora.langs.configuration.model.LanguageConfiguration
import io.github.rosemoe.sora.langs.configuration.model.OnEnterRule
import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import io.github.rosemoe.sora.langs.configuration.supports.CharacterPairSupport
import io.github.rosemoe.sora.langs.configuration.supports.IndentRulesSupport
import io.github.rosemoe.sora.langs.configuration.supports.OnEnterSupport
import io.github.rosemoe.sora.langs.configuration.utils.RegExpUtils
import io.github.rosemoe.sora.langs.configuration.utils.TextUtils
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageConfigurationSupportsTest {

    @Test
    fun characterPairSupportUsesConfiguredPairsAndBracketFallback() {
        val explicit = LanguageConfiguration.load(StringReader("""
            {
              "brackets": [["<", ">"]],
              "autoClosingPairs": [
                ["{", "}"],
                { "open": "/*", "close": "*/", "notIn": ["string"] }
              ],
              "surroundingPairs": [["(", ")"]],
              "autoCloseBefore": "abc"
            }
        """.trimIndent()))!!
        val support = CharacterPairSupport(explicit)
        assertEquals(2, support.autoClosingPairs.size)
        assertEquals(listOf("string"), support.autoClosingPairs[1].notIn)
        assertEquals(1, support.surroundingPairs.size)
        assertEquals("abc", support.autoCloseBefore)
        assertEquals("/*", support.getAutoClosingPair("/", 1, "*")?.open)
        assertNull(support.getAutoClosingPair("", 0, ""))

        val fallback = CharacterPairSupport(LanguageConfiguration.load(StringReader("""
            { "brackets": [["[", "]"], ["(", ")"]] }
        """.trimIndent()))!!)
        assertEquals(2, fallback.autoClosingPairs.size)
        assertEquals("(", fallback.autoClosingPairs[1].open)
        assertEquals(CharacterPairSupport.DEFAULT_AUTOCLOSE_BEFORE_LANGUAGE_DEFINED, fallback.autoCloseBefore)
        assertEquals(fallback.autoClosingPairs.map { it.open }, fallback.surroundingPairs.map { it.open })
    }

    @Test
    fun indentRulesSupportUsesPartialMatchingAndReportsMetadata() {
        val rules = LanguageConfiguration.load(StringReader("""
            {
              "indentationRules": {
                "increaseIndentPattern": "^\\s*\\{$",
                "decreaseIndentPattern": "^\\s*\\}$",
                "indentNextLinePattern": "^\\s*if\\b.*$",
                "unIndentedLinePattern": "^\\s*#"
              }
            }
        """.trimIndent()))!!.indentationRules!!
        val support = IndentRulesSupport(rules)
        assertTrue(support.shouldIncrease("  {"))
        assertFalse(support.shouldIncrease("  { x"))
        assertTrue(support.shouldDecrease("}"))
        assertTrue(support.shouldIndentNextLine("if (x)"))
        assertTrue(support.shouldIgnore("#pragma once"))
        assertEquals(IndentRulesSupport.IndentConsts.INCREASE_MASK, support.getIndentMetadata("{"))
        assertEquals(IndentRulesSupport.IndentConsts.DECREASE_MASK, support.getIndentMetadata("}"))
        assertEquals(IndentRulesSupport.IndentConsts.INDENT_NEXTLINE_MASK, support.getIndentMetadata("if (x)"))
        assertEquals(IndentRulesSupport.IndentConsts.UNINDENT_MASK, support.getIndentMetadata("#pragma once"))

        val optionalUnset = IndentRulesSupport(
            IndentationRules(RegExPattern.of("\\}"), RegExPattern.of("\\{"), null, null)
        )
        assertFalse(optionalUnset.shouldIndentNextLine("if"))
        assertFalse(optionalUnset.shouldIgnore("#"))
        assertEquals(0, optionalUnset.getIndentMetadata("plain"))
    }

    @Test
    fun onEnterSupportAppliesRulePriorityAndBracketActions() {
        val rules = listOf(
            OnEnterRule(
                RegExPattern.of("^\\s*//"),
                RegExPattern.of("\\S"),
                RegExPattern.of("class\\s+"),
                EnterAction(IndentAction.None, "// ", null)
            )
        )
        val support = OnEnterSupport(listOf(CharacterPair("{", "}")), rules)
        val ruleAction = support.onEnter("class Foo", "  //", "text")!!
        assertEquals(IndentAction.None, ruleAction.indentAction)
        assertEquals("// ", ruleAction.appendText)
        assertNull(support.onEnter("", "  //", "text"))
        assertEquals(IndentAction.IndentOutdent, support.onEnter("", "if (x) {", "}")?.indentAction)
        assertEquals(IndentAction.Indent, support.onEnter("", "if (x) {", "")?.indentAction)
        assertNull(support.onEnter("", "", "}"))

        val defaultSupport = OnEnterSupport(null, null)
        assertEquals(IndentAction.IndentOutdent, defaultSupport.onEnter("", "(", ")")?.indentAction)
        assertNull(defaultSupport.onEnter("", "text", ""))

        val customSupport = OnEnterSupport(listOf(CharacterPair("<", ">")), emptyList())
        assertEquals(IndentAction.IndentOutdent, customSupport.onEnter("", "<", ">")?.indentAction)
        assertNull(customSupport.onEnter("", "(", ")"))
    }

    @Test
    fun regexpUtilsEscapesSpecialCharacters() {
        assertEquals(
            "a\\(\\)\\[\\]\\{\\}\\*\\+\\?\\|\\^\\$\\.\\\\\\-\\#",
            RegExpUtils.escapeRegExpCharacters("a()[]{}*+?|^$.\\-#")
        )
        assertNotNull(RegExpUtils.create("a+"))
        assertNull(RegExpUtils.create("("))
    }

    @Test
    fun textUtilsPreservesIndentationNormalizationBehavior() {
        assertEquals("  x", TextUtils.normalizeIndentation("  x", 4, true))
        assertEquals("\t  x", TextUtils.normalizeIndentation("      x", 4, false))
        assertEquals("    x", TextUtils.normalizeIndentation("\tx", 4, true))
        assertEquals("  ", TextUtils.getLeadingWhitespace("  abc"))
        assertEquals("", TextUtils.getLeadingWhitespace("abc"))
        assertEquals("    \t", TextUtils.getIndentationFromWhitespace("    \tx", 4, true))
        assertEquals("\t", TextUtils.getIndentationFromWhitespace("\tx", 4, false))
        assertEquals(6, TextUtils.startIndexOfOffsetTouchingString("apple banana", 8, "banana"))
        assertEquals(-1, TextUtils.startIndexOfOffsetTouchingString("apple", 2, "zzz"))
    }
}
