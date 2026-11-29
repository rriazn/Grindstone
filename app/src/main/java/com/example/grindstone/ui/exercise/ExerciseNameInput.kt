package com.example.grindstone.ui.exercise

enum class NameError { Empty, TooLong, Duplicate }

/** Validation of the name field; callers store the trimmed input */
object ExerciseNameInput {
    const val MAX_LENGTH = 40

    /** Null when valid; [takenNames] excludes the edited exercise's own name */
    fun error(input: String, takenNames: Collection<String>): NameError? {
        val trimmed = input.trim()
        return when {
            trimmed.isEmpty() -> NameError.Empty
            trimmed.length > MAX_LENGTH -> NameError.TooLong
            takenNames.any { it.trim().equals(trimmed, ignoreCase = true) } -> NameError.Duplicate
            else -> null
        }
    }
}
