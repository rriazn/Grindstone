package com.example.grindstone.ui.routine

import com.example.grindstone.ui.workout.InputError
import com.example.grindstone.ui.workout.Parsed
import com.example.grindstone.ui.workout.SetInput
import java.math.BigDecimal
import java.math.RoundingMode

enum class RepRangeError { NotANumber, OutOfRange, MinAboveMax }

sealed interface RepRange {
    /** Both fields empty, the exercise has no rep target */
    data object None : RepRange
    data class Valid(val min: Int, val max: Int) : RepRange
    data class Invalid(val error: RepRangeError) : RepRange
}

/** Parsing and validation of the raw text typed into a routine's target fields */
object RoutineInput {
    const val MIN_SETS = 1
    const val MAX_SETS = 20

    fun clampSets(sets: Int): Int = sets.coerceIn(MIN_SETS, MAX_SETS)

    /** Empty fields mean no target, a single value is an exact target, two values are a range */
    fun parseRepRange(min: String, max: String): RepRange {
        val filled = listOf(min, max).filter { it.isNotBlank() }
        if (filled.isEmpty()) return RepRange.None
        val values = filled.map { text ->
            when (val parsed = SetInput.parseReps(text)) {
                is Parsed.Valid -> parsed.value
                is Parsed.Invalid -> return RepRange.Invalid(
                    if (parsed.error == InputError.OutOfRange) RepRangeError.OutOfRange else RepRangeError.NotANumber,
                )
            }
        }
        val low = values.first()
        val high = values.last()
        return if (low <= high) RepRange.Valid(low, high) else RepRange.Invalid(RepRangeError.MinAboveMax)
    }

    /** Empty means no target; otherwise minutes as in [SetInput.parseDurationSeconds] */
    fun parseTargetDuration(input: String): Parsed<Int?> {
        if (input.isBlank()) return Parsed.Valid(null)
        return when (val parsed = SetInput.parseDurationSeconds(input)) {
            is Parsed.Valid -> Parsed.Valid(parsed.value)
            is Parsed.Invalid -> parsed
        }
    }

    /** Minutes as typed back into the field: whole numbers stay whole, "1.5" keeps its decimal */
    fun formatMinutes(seconds: Int): String =
        BigDecimal(seconds).divide(BigDecimal(60), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}
