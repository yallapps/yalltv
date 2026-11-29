package com.yallapps.yalltv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLayoutTest {

    @Test
    fun `encode and decode keep order and hidden rows`() {
        val layout = HomeLayout().toggled(HomeRow.TOP_SERIES).moved(HomeRow.BROWSE, -10)
        assertEquals(HomeRow.BROWSE, layout.order.first())
        assertFalse(layout.isVisible(HomeRow.TOP_SERIES))
        assertEquals(layout, HomeLayout.decode(layout.encode()))
    }

    @Test
    fun `decode ignores unknown rows and appends missing ones`() {
        val layout = HomeLayout.decode("BROWSE,-OLD_ROW,-CONTINUE,BROWSE")
        assertEquals(HomeRow.BROWSE, layout.order[0])
        assertEquals(HomeRow.CONTINUE, layout.order[1])
        assertEquals(HomeRow.entries.toSet(), layout.order.toSet())
        assertEquals(setOf(HomeRow.CONTINUE), layout.hidden)
        assertEquals(HomeLayout(), HomeLayout.decode(null))
    }

    @Test
    fun `moving past the ends does nothing`() {
        val layout = HomeLayout()
        assertEquals(layout, layout.moved(HomeRow.FEATURED, -1))
        assertEquals(layout, layout.moved(HomeRow.BROWSE, 1))
        assertEquals(HomeRow.CONTINUE, layout.moved(HomeRow.CONTINUE, -1).order.first())
    }

    @Test
    fun `detects genres in category names`() {
        assertEquals(Genre.ACTION, GenreDetector.detect("FR | ACTION"))
        assertEquals(Genre.COMEDY, GenreDetector.detect("VOD - Comédies"))
        assertEquals(Genre.SCIFI, GenreDetector.detect("EN: Sci-Fi & Fantasy"))
        assertEquals(Genre.ANIMATION, GenreDetector.detect("Dessins animés"))
        assertEquals(Genre.HORROR, GenreDetector.detect("أفلام الرعب"))
        assertEquals(Genre.THRILLER, GenreDetector.detect("إثارة"))
        assertEquals(Genre.DOCUMENTARY, GenreDetector.detect("DOCUMENTAIRES 4K"))
        assertNull(GenreDetector.detect("Netflix 2024"))
        assertNull(GenreDetector.detect("Fractions")) // "action" inside a word
    }
}
