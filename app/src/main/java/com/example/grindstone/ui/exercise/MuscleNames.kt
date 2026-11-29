package com.example.grindstone.ui.exercise

import androidx.annotation.StringRes
import com.example.grindstone.R
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle

@StringRes
fun muscleNameRes(muscle: Muscle): Int = when (muscle) {
    Muscle.CHEST -> R.string.muscle_chest
    Muscle.SHOULDERS -> R.string.muscle_shoulders
    Muscle.BICEPS -> R.string.muscle_biceps
    Muscle.TRICEPS -> R.string.muscle_triceps
    Muscle.FOREARMS -> R.string.muscle_forearms
    Muscle.UPPER_BACK -> R.string.muscle_upper_back
    Muscle.LATS -> R.string.muscle_lats
    Muscle.LOWER_BACK -> R.string.muscle_lower_back
    Muscle.ABS -> R.string.muscle_abs
    Muscle.OBLIQUES -> R.string.muscle_obliques
    Muscle.GLUTES -> R.string.muscle_glutes
    Muscle.QUADS -> R.string.muscle_quads
    Muscle.HAMSTRINGS -> R.string.muscle_hamstrings
    Muscle.ADDUCTORS -> R.string.muscle_adductors
    Muscle.CALVES -> R.string.muscle_calves
}

@StringRes
fun exerciseTypeNameRes(type: ExerciseType): Int = when (type) {
    ExerciseType.WEIGHT_REPS -> R.string.exercise_type_weight_reps
    ExerciseType.REPS -> R.string.exercise_type_reps
    ExerciseType.CARDIO -> R.string.exercise_type_cardio
    ExerciseType.STRETCHING -> R.string.exercise_type_stretching
}
