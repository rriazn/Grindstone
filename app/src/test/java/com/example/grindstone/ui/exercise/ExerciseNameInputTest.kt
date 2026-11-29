package com.example.grindstone.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseNameInputTest {

    @Test
    fun blankIsEmpty() {
        assertEquals(NameError.Empty, ExerciseNameInput.error("   ", emptyList()))
    }

    @Test
    fun fortyCharactersAfterTrimIsValid() {
        assertNull(ExerciseNameInput.error("  " + "a".repeat(40) + " ", emptyList()))
        assertEquals(NameError.TooLong, ExerciseNameInput.error("a".repeat(41), emptyList()))
    }

    @Test
    fun duplicateIgnoresCaseAndSurroundingSpaces() {
        assertEquals(NameError.Duplicate, ExerciseNameInput.error("  plank ", listOf("Plank")))
    }

    @Test
    fun differentNameIsValid() {
        assertNull(ExerciseNameInput.error("Side plank", listOf("Plank")))
    }
}
