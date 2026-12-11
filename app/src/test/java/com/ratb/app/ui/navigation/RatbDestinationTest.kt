package com.ratb.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class RatbDestinationTest {

    @Test
    fun nextDestination_wrapsCyclically() {
        assertEquals(RatbDestination.LIBRARY, RatbDestination.AZKAR.next())
        assertEquals(RatbDestination.TASBIH, RatbDestination.LIBRARY.next())
        assertEquals(RatbDestination.SETTINGS, RatbDestination.TASBIH.next())
        assertEquals(RatbDestination.AZKAR, RatbDestination.SETTINGS.next())
    }

    @Test
    fun previousDestination_wrapsCyclically() {
        assertEquals(RatbDestination.SETTINGS, RatbDestination.AZKAR.previous())
        assertEquals(RatbDestination.AZKAR, RatbDestination.LIBRARY.previous())
        assertEquals(RatbDestination.LIBRARY, RatbDestination.TASBIH.previous())
        assertEquals(RatbDestination.TASBIH, RatbDestination.SETTINGS.previous())
    }
}
