package io.github.rosemoe.sora.langs.configuration

import io.github.rosemoe.sora.langs.configuration.model.RegExPattern
import io.github.rosemoe.sora.langs.textmate.onig.TextMateOnigLib
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnigRegexProviderTest {

    @Test
    fun textMateOnigLibRegistersFallbackForOnigOnlyPatterns() {
        TextMateOnigLib.getInstance()
        assertNotNull(RegExPattern.getFallbackProvider())
        // \K is supported by Oniguruma but rejected by Java's Pattern.
        val pattern = RegExPattern.ofNullable("foo\\Kbar")
        assertNotNull(pattern)
        assertTrue(pattern!!.matchesPartially("foobar"))
    }
}
