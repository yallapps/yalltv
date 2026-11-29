package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VodFilterTest {

    @Test
    fun `decades map to year ranges`() {
        assertEquals(2010 to 2019, VodFilter(decade = 2010).let { it.yearFrom to it.yearTo })
        assertEquals(1 to 1979, VodFilter(decade = VodFilter.OLDER).let { it.yearFrom to it.yearTo })
        assertNull(VodFilter().yearFrom)
    }

    @Test
    fun `encode and decode round trip, unknown values fall back`() {
        val filter = VodFilter(VodSort.RATING, decade = 1990, minRating = 7)
        assertEquals(filter, VodFilter.decode(filter.encode()))
        assertEquals(VodFilter(), VodFilter.decode("BOGUS|1993|11"))
        assertEquals(VodFilter(), VodFilter.decode(null))
    }

    @Test
    fun `only filters narrow the grid`() {
        assertTrue(VodFilter().isDefault)
        assertFalse(VodFilter(sort = VodSort.NAME).narrows)
        assertTrue(VodFilter(minRating = 6).narrows)
    }
}
