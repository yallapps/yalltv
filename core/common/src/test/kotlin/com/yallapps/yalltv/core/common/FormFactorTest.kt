package com.yallapps.yalltv.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormFactorTest {

    @Test
    fun `television ui mode resolves to TV`() {
        assertEquals(FormFactor.TV, FormFactor.resolve(isTelevisionUiMode = true, hasLeanbackFeature = false))
    }

    @Test
    fun `leanback feature alone resolves to TV`() {
        assertEquals(FormFactor.TV, FormFactor.resolve(isTelevisionUiMode = false, hasLeanbackFeature = true))
    }

    @Test
    fun `phone signals resolve to MOBILE`() {
        assertEquals(FormFactor.MOBILE, FormFactor.resolve(isTelevisionUiMode = false, hasLeanbackFeature = false))
    }

    @Test
    fun `override wins over device signals and is case insensitive`() {
        assertEquals(FormFactor.MOBILE, FormFactor.resolve(true, true, override = " Mobile "))
        assertEquals(FormFactor.TV, FormFactor.resolve(false, false, override = "TV"))
    }

    @Test
    fun `unknown override is ignored`() {
        assertEquals(FormFactor.MOBILE, FormFactor.resolve(false, false, override = "watch"))
    }
}
