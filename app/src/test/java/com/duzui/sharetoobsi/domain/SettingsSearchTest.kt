package com.duzui.sharetoobsi.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    @Test
    fun `blank query matches everything`() {
        assertTrue(SettingsSearch.matches("   ", "Write target"))
    }

    @Test
    fun `matches case insensitively across multiple fields`() {
        assertTrue(SettingsSearch.matches("vault quotes", "Write target", "random · Quotes worth keeping", "vault note"))
        assertTrue(SettingsSearch.matches("REGEX", "自定义规则", "custom regex rules"))
    }

    @Test
    fun `requires all tokens to match`() {
        assertFalse(SettingsSearch.matches("vault kindle", "Write target", "random · Quotes worth keeping"))
    }
}
