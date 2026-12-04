package com.example.grindstone.ui.routine

import com.example.grindstone.ui.workout.InputError
import com.example.grindstone.ui.workout.Parsed
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutineInputTest {
    @Test
    fun emptyFieldsMeanNoRepTarget() {
        assertEquals(RepRange.None, RoutineInput.parseRepRange("", ""))
        assertEquals(RepRange.None, RoutineInput.parseRepRange("  ", ""))
    }

    @Test
    fun aSingleValueInEitherFieldIsAnExactTarget() {
        assertEquals(RepRange.Valid(8, 8), RoutineInput.parseRepRange("8", ""))
        assertEquals(RepRange.Valid(10, 10), RoutineInput.parseRepRange("", "10"))
    }

    @Test
    fun twoValuesAreARange() {
        assertEquals(RepRange.Valid(8, 12), RoutineInput.parseRepRange("8", "12"))
        assertEquals(RepRange.Valid(8, 8), RoutineInput.parseRepRange("8", "8"))
        assertEquals(RepRange.Valid(8, 12), RoutineInput.parseRepRange(" 8 ", " 12 "))
    }

    @Test
    fun minAboveMaxIsRejected() {
        assertEquals(RepRange.Invalid(RepRangeError.MinAboveMax), RoutineInput.parseRepRange("12", "8"))
    }

    @Test
    fun nonNumbersAreRejected() {
        assertEquals(RepRange.Invalid(RepRangeError.NotANumber), RoutineInput.parseRepRange("abc", ""))
        assertEquals(RepRange.Invalid(RepRangeError.NotANumber), RoutineInput.parseRepRange("8", "1.5"))
    }

    @Test
    fun repsOutsideTheLoggableRangeAreRejected() {
        assertEquals(RepRange.Invalid(RepRangeError.OutOfRange), RoutineInput.parseRepRange("0", ""))
        assertEquals(RepRange.Invalid(RepRangeError.OutOfRange), RoutineInput.parseRepRange("8", "1000"))
    }

    @Test
    fun emptyDurationMeansNoTarget() {
        assertEquals(Parsed.Valid(null), RoutineInput.parseTargetDuration(""))
        assertEquals(Parsed.Valid(null), RoutineInput.parseTargetDuration("  "))
    }

    @Test
    fun durationIsMinutesConvertedToSeconds() {
        assertEquals(Parsed.Valid(600), RoutineInput.parseTargetDuration("10"))
        assertEquals(Parsed.Valid(90), RoutineInput.parseTargetDuration("1,5"))
    }

    @Test
    fun invalidDurationKeepsItsError() {
        assertEquals(Parsed.Invalid(InputError.OutOfRange), RoutineInput.parseTargetDuration("0"))
        assertEquals(Parsed.Invalid(InputError.NotANumber), RoutineInput.parseTargetDuration("abc"))
        assertEquals(Parsed.Invalid(InputError.TooManyDecimals), RoutineInput.parseTargetDuration("1.55"))
    }

    @Test
    fun setsAreClampedToTheAllowedRange() {
        assertEquals(1, RoutineInput.clampSets(0))
        assertEquals(5, RoutineInput.clampSets(5))
        assertEquals(20, RoutineInput.clampSets(21))
    }

    @Test
    fun formatMinutesRoundTripsWithTheParser() {
        assertEquals("10", RoutineInput.formatMinutes(600))
        assertEquals("1.5", RoutineInput.formatMinutes(90))
        assertEquals(Parsed.Valid(90), RoutineInput.parseTargetDuration(RoutineInput.formatMinutes(90)))
    }
}
