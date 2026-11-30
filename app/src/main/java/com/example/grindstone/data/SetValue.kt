package com.example.grindstone.data

/** What a set logged; the kind follows the exercise type */
sealed interface SetValue {
    data class WeightReps(val reps: Int, val weightKg: Double) : SetValue
    data class Reps(val reps: Int) : SetValue
    data class Duration(val seconds: Int) : SetValue
}

fun WorkoutSet.value(): SetValue = when {
    durationSeconds != null -> SetValue.Duration(durationSeconds)
    reps != null && weightKg != null -> SetValue.WeightReps(reps, weightKg)
    reps != null -> SetValue.Reps(reps)
    else -> error("Set $id has no value")
}

fun WorkoutSet.Companion.of(id: String, exerciseId: String, value: SetValue, createdAt: Long): WorkoutSet =
    when (value) {
        is SetValue.WeightReps -> WorkoutSet(id, exerciseId, value.reps, value.weightKg, null, createdAt)
        is SetValue.Reps -> WorkoutSet(id, exerciseId, value.reps, null, null, createdAt)
        is SetValue.Duration -> WorkoutSet(id, exerciseId, null, null, value.seconds, createdAt)
    }
