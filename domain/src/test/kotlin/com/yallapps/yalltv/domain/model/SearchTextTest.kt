package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchTextTest {
    @Test
    fun `removes accents, case and extra spaces`() {
        assertEquals("tele ete", SearchText.normalize("  Télé   ÉTÉ "))
        assertEquals("canal+ sport hd", SearchText.normalize("Canal+ Sport HD"))
        assertEquals("francais", SearchText.normalize("Français"))
    }
}
