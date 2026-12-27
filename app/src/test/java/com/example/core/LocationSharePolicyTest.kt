package com.example.core

import org.junit.Assert.*
import org.junit.Test

class LocationSharePolicyTest {
    @Test fun coordinatesSentAreRoundedToDisclosedPrecision() {
        val location = LocationSharePolicy.approximate(28.612345, 77.219876)
        assertEquals(28.612 to 77.220, location)
        assertEquals("28.612, 77.220", LocationSharePolicy.label(location!!.first, location.second))
    }

    @Test fun rejectNonFiniteAndOutOfRangeLocations() {
        assertNull(LocationSharePolicy.approximate(Double.NaN, 0.0))
        assertNull(LocationSharePolicy.approximate(91.0, 0.0))
        assertNull(LocationSharePolicy.approximate(0.0, -181.0))
        assertEquals(-90.0 to 180.0, LocationSharePolicy.approximate(-90.0, 180.0))
    }
}
