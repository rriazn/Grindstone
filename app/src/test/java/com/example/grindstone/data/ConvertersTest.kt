package com.example.grindstone.data

import com.example.grindstone.data.Muscle.CHEST
import com.example.grindstone.data.Muscle.TRICEPS
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun musclesRoundTripInOrdinalOrder() {
        assertEquals(setOf(CHEST, TRICEPS), converters.toMuscles(converters.fromMuscles(setOf(TRICEPS, CHEST))))
        assertEquals("CHEST,TRICEPS", converters.fromMuscles(setOf(TRICEPS, CHEST)))
    }

    @Test
    fun emptySetIsTheEmptyString() {
        assertEquals("", converters.fromMuscles(emptySet()))
        assertEquals(emptySet<Muscle>(), converters.toMuscles(""))
    }
}
