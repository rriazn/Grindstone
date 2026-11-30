package com.example.grindstone.data

import com.example.grindstone.data.SetValue.Duration
import com.example.grindstone.data.SetValue.Reps
import com.example.grindstone.data.SetValue.WeightReps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetValueTest {
    @Test
    fun everyKindRoundTripsThroughAWorkoutSet() {
        listOf(WeightReps(5, 102.5), Reps(12), Duration(90)).forEach { value ->
            assertEquals(value, WorkoutSet.of("i", "e", value, 0).value())
        }
    }

    @Test
    fun zeroKilogramsStaysWeightAndReps() {
        val set = WorkoutSet.of("i", "e", WeightReps(5, 0.0), 0)

        assertEquals(5, set.reps)
        assertEquals(0.0, set.weightKg)
        assertNull(set.durationSeconds)
    }
}
