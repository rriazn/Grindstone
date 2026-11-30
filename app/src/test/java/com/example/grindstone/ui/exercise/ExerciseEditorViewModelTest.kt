package com.example.grindstone.ui.exercise

import androidx.lifecycle.SavedStateHandle
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.data.SetValue
import com.example.grindstone.testing.FakeExerciseRepository
import com.example.grindstone.testing.FakeWorkoutRepository
import com.example.grindstone.testing.MainDispatcherRule
import com.example.grindstone.testing.customExercise
import com.example.grindstone.ui.ExerciseEditorDestination
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val workouts = FakeWorkoutRepository()
    private val exercises = FakeExerciseRepository(workouts = workouts)

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        ExerciseEditorViewModel(exercises, workouts, savedState)

    /** Keeps uiState subscribed (it uses WhileSubscribed) so `.value` stays current */
    private fun TestScope.collecting(viewModel: ExerciseEditorViewModel) = viewModel.also {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.uiState.collect() }
    }

    @Test
    fun startsWithEmptyDraft() = runTest {
        val viewModel = collecting(createViewModel())

        assertEquals(ExerciseEditorUiState(), viewModel.uiState.value)
    }

    @Test
    fun saveNeedsValidNameAndPrimaryMuscle() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(ExerciseEditorEvent.NameChanged("Plank"))
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))
        assertTrue(viewModel.uiState.value.canSave)

        viewModel.onEvent(ExerciseEditorEvent.NameChanged("  "))
        assertFalse(viewModel.uiState.value.canSave)
        assertNull(viewModel.uiState.value.nameError)
    }

    @Test
    fun duplicateNameIsShownLiveIgnoringCase() = runTest {
        exercises.exercises.update { it + customExercise("p", ExerciseType.REPS, name = "Plank") }
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))

        viewModel.onEvent(ExerciseEditorEvent.NameChanged(" plank"))

        assertEquals(NameError.Duplicate, viewModel.uiState.value.nameError)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun choosingPrimaryRemovesItFromSecondaries() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.ABS))
        viewModel.onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.OBLIQUES))

        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))
        assertEquals(setOf(Muscle.OBLIQUES), viewModel.uiState.value.secondaryMuscles)

        viewModel.onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.ABS))
        assertEquals(setOf(Muscle.OBLIQUES), viewModel.uiState.value.secondaryMuscles)
    }

    @Test
    fun savingCreatesAndReportsTheId() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(ExerciseEditorEvent.NameChanged(" Plank "))
        viewModel.onEvent(ExerciseEditorEvent.TypeSelected(ExerciseType.STRETCHING))
        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))
        viewModel.onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.OBLIQUES))

        viewModel.onEvent(ExerciseEditorEvent.Save)

        assertEquals(
            Exercise("exercise-1", 10, "Plank", ExerciseType.STRETCHING, Muscle.ABS, setOf(Muscle.OBLIQUES)),
            exercises.exercises.value.last(),
        )
        assertEquals(EditorResult.Saved("exercise-1"), viewModel.uiState.value.result)
    }

    @Test
    fun doubleTapOnSaveCreatesOneExercise() = runTest {
        val gate = CompletableDeferred<Unit>()
        exercises.writeGate = gate
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(ExerciseEditorEvent.NameChanged("Plank"))
        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))

        viewModel.onEvent(ExerciseEditorEvent.Save)
        viewModel.onEvent(ExerciseEditorEvent.Save)

        assertTrue(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.canSave)
        gate.complete(Unit)
        assertEquals(1, exercises.exercises.value.count { it.name == "Plank" })
    }

    @Test
    fun nameTakenAtSaveTimeShowsErrorAndNoResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        exercises.writeGate = gate
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(ExerciseEditorEvent.NameChanged("Plank"))
        viewModel.onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS))
        viewModel.onEvent(ExerciseEditorEvent.Save)

        exercises.exercises.update { it + customExercise("p", ExerciseType.REPS, name = "Plank") }
        gate.complete(Unit)

        with(viewModel.uiState.value) {
            assertEquals(NameError.Duplicate, nameError)
            assertFalse(isSaving)
            assertNull(result)
        }
    }

    private fun editViewModel(id: String) =
        createViewModel(SavedStateHandle(mapOf(ExerciseEditorDestination.KEY_EXERCISE_ID to id)))

    @Test
    fun editPrefillsFromTheExercise() = runTest {
        val viewModel = collecting(editViewModel("squat"))

        with(viewModel.uiState.value) {
            assertEquals("squat", exerciseId)
            assertTrue(usesTranslatedName)
            assertEquals("", name)
            assertEquals(ExerciseType.WEIGHT_REPS, type)
            assertEquals(Muscle.QUADS, primaryMuscle)
            assertEquals(setOf(Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.LOWER_BACK), secondaryMuscles)
            assertTrue(canSave)
            assertFalse(isLoading)
        }
    }

    @Test
    fun unknownIdReportsNotFound() = runTest {
        val viewModel = collecting(editViewModel("gone"))

        assertEquals(EditorResult.NotFound, viewModel.uiState.value.result)
    }

    @Test
    fun typeIsLockedOnceSetsExist() = runTest {
        exercises.exercises.update { it + customExercise("push_up", ExerciseType.REPS) }
        workouts.addSet("push_up", SetValue.Reps(10))
        workouts.addSet("push_up", SetValue.Reps(12))
        val viewModel = collecting(editViewModel("push_up"))

        assertTrue(viewModel.uiState.value.typeLocked)
        assertEquals(2, viewModel.uiState.value.setCount)
        viewModel.onEvent(ExerciseEditorEvent.TypeSelected(ExerciseType.CARDIO))
        assertEquals(ExerciseType.REPS, viewModel.uiState.value.type)
    }

    @Test
    fun typeCanChangeWithoutSets() = runTest {
        exercises.exercises.update { it + customExercise("run", ExerciseType.CARDIO) }
        val viewModel = collecting(editViewModel("run"))

        viewModel.onEvent(ExerciseEditorEvent.TypeSelected(ExerciseType.STRETCHING))
        viewModel.onEvent(ExerciseEditorEvent.Save)

        assertEquals(ExerciseType.STRETCHING, viewModel.uiState.value.type)
        assertEquals(ExerciseType.STRETCHING, exercises.exercises.value.single { it.id == "run" }.type)
    }

    @Test
    fun editingBuiltInWithoutTypingKeepsTranslatedName() = runTest {
        val viewModel = collecting(editViewModel("bench_press"))

        viewModel.onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.FOREARMS))
        viewModel.onEvent(ExerciseEditorEvent.Save)

        val stored = exercises.exercises.value.single { it.id == "bench_press" }
        assertNull(stored.name)
        assertEquals(setOf(Muscle.SHOULDERS, Muscle.TRICEPS, Muscle.FOREARMS), stored.secondaryMuscles)
        assertEquals(EditorResult.Saved("bench_press"), viewModel.uiState.value.result)
    }

    @Test
    fun typingANameForABuiltInStoresIt() = runTest {
        val viewModel = collecting(editViewModel("bench_press"))

        viewModel.onEvent(ExerciseEditorEvent.NameChanged(" Flat Bench "))
        assertFalse(viewModel.uiState.value.usesTranslatedName)
        viewModel.onEvent(ExerciseEditorEvent.Save)

        assertEquals("Flat Bench", exercises.exercises.value.single { it.id == "bench_press" }.name)
    }

    @Test
    fun clearingTheNameOfABuiltInIsEmptyNotTranslated() = runTest {
        val viewModel = collecting(editViewModel("bench_press"))

        viewModel.onEvent(ExerciseEditorEvent.NameChanged(""))

        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun renamingOwnExerciseByCaseIsAllowed() = runTest {
        exercises.exercises.update { it + customExercise("plank", ExerciseType.STRETCHING, name = "plank") }
        val viewModel = collecting(editViewModel("plank"))

        viewModel.onEvent(ExerciseEditorEvent.NameChanged("Plank"))
        assertNull(viewModel.uiState.value.nameError)
        viewModel.onEvent(ExerciseEditorEvent.Save)

        assertEquals("Plank", exercises.exercises.value.single { it.id == "plank" }.name)
    }

    @Test
    fun renamingToAnotherExercisesNameIsADuplicate() = runTest {
        exercises.exercises.update { it + customExercise("plank", ExerciseType.STRETCHING, name = "Plank") }
        val viewModel = collecting(editViewModel("squat"))

        viewModel.onEvent(ExerciseEditorEvent.NameChanged("plank"))

        assertEquals(NameError.Duplicate, viewModel.uiState.value.nameError)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun deleteAsksForConfirmationWithSetCount() = runTest {
        repeat(3) { workouts.addSet("squat", SetValue.WeightReps(5, 100.0)) }
        val viewModel = collecting(editViewModel("squat"))

        viewModel.onEvent(ExerciseEditorEvent.RequestDelete)
        assertTrue(viewModel.uiState.value.confirmingDelete)
        assertEquals(3, viewModel.uiState.value.setCount)

        viewModel.onEvent(ExerciseEditorEvent.DismissDelete)
        assertFalse(viewModel.uiState.value.confirmingDelete)
        assertTrue(exercises.exercises.value.any { it.id == "squat" })
    }

    @Test
    fun requestDeleteIsIgnoredWhileCreating() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(ExerciseEditorEvent.RequestDelete)

        assertFalse(viewModel.uiState.value.confirmingDelete)
    }

    @Test
    fun confirmDeleteRemovesExerciseAndItsSets() = runTest {
        workouts.addSet("squat", SetValue.WeightReps(5, 100.0))
        workouts.addSet("dip", SetValue.WeightReps(8, 0.0))
        val viewModel = collecting(editViewModel("squat"))
        viewModel.onEvent(ExerciseEditorEvent.RequestDelete)

        viewModel.onEvent(ExerciseEditorEvent.ConfirmDelete)

        assertTrue(exercises.exercises.value.none { it.id == "squat" })
        assertEquals(listOf("dip"), workouts.sets.value.map { it.exerciseId })
        assertEquals(EditorResult.Deleted, viewModel.uiState.value.result)
    }
}
