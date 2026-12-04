package com.example.grindstone.ui.routine

import androidx.lifecycle.SavedStateHandle
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.RoutineItem
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SetTarget
import com.example.grindstone.data.SetValue.WeightReps
import com.example.grindstone.testing.FakeExerciseRepository
import com.example.grindstone.testing.FakeRoutineRepository
import com.example.grindstone.testing.FakeSessionRepository
import com.example.grindstone.testing.FakeWorkoutRepository
import com.example.grindstone.testing.MainDispatcherRule
import com.example.grindstone.testing.customExercise
import com.example.grindstone.testing.item
import com.example.grindstone.ui.RoutineEditorDestination
import com.example.grindstone.ui.exercise.ExerciseNameInput
import com.example.grindstone.ui.exercise.NameError
import com.example.grindstone.ui.workout.InputError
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

@OptIn(ExperimentalCoroutinesApi::class)
class RoutineEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val workouts = FakeWorkoutRepository()
    private val exercises = FakeExerciseRepository(
        SEEDED_EXERCISES + customExercise("run", ExerciseType.CARDIO, name = "Run") +
            customExercise("push_up", ExerciseType.REPS, name = "Push-up"),
        workouts,
    )
    private val routines = FakeRoutineRepository()
    private val sessions = FakeSessionRepository(routines, workouts)

    private fun createViewModel(routineId: String? = null, editsWorkout: Boolean = false) = RoutineEditorViewModel(
        exercises,
        routines,
        sessions,
        SavedStateHandle(
            mapOf(
                RoutineEditorDestination.KEY_ROUTINE_ID to routineId,
                RoutineEditorDestination.KEY_EDITS_ACTIVE_WORKOUT to editsWorkout,
            ),
        ),
    )

    /** Keeps uiState subscribed (it uses WhileSubscribed) so `.value` stays current */
    private fun TestScope.collecting(viewModel: RoutineEditorViewModel) = viewModel.also {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.uiState.collect() }
    }

    private fun RoutineEditorViewModel.add(vararg ids: String) = ids.forEach { onEvent(RoutineEditorEvent.AddExercise(it)) }

    private fun RoutineEditorViewModel.itemIds() = uiState.value.items.map { it.exercise.id }

    private fun savedItems(): List<RoutineItem> =
        routines.routines.value.single().items.map { RoutineItem(it.exerciseId, it.target) }

    @Test
    fun startsAsAnEmptyNewRoutine() = runTest {
        val viewModel = collecting(createViewModel())

        with(viewModel.uiState.value) {
            assertFalse(isLoading)
            assertEquals(EditorMode.Create, mode)
            assertEquals("", name)
            assertEquals(emptyList<EditableItem>(), items)
            assertEquals(exercises.exercises.value, availableExercises)
            assertFalse(canSave)
        }
    }

    @Test
    fun saveNeedsAValidNameAndAtLeastOneExercise() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day"))
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.add("dip")
        assertTrue(viewModel.uiState.value.canSave)

        viewModel.onEvent(RoutineEditorEvent.NameChanged("  "))
        assertFalse(viewModel.uiState.value.canSave)
        assertNull(viewModel.uiState.value.nameError)
    }

    @Test
    fun addedExercisesStartWithThreeSetsAndLeaveThePicker() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(RoutineEditorEvent.RequestAddExercise)
        assertTrue(viewModel.uiState.value.choosingExercise)
        viewModel.add("dip")

        with(viewModel.uiState.value) {
            assertFalse(choosingExercise)
            assertEquals(listOf("dip"), items.map { it.exercise.id })
            assertEquals(3, items.single().sets)
            assertTrue("dip" !in availableExercises.map { it.id })
        }
    }

    @Test
    fun anExerciseCanOnlyBeAddedOnce() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.add("dip", "dip")

        assertEquals(listOf("dip"), viewModel.itemIds())
    }

    @Test
    fun dismissingThePickerAddsNothing() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.RequestAddExercise)

        viewModel.onEvent(RoutineEditorEvent.DismissAddExercise)

        assertFalse(viewModel.uiState.value.choosingExercise)
        assertEquals(emptyList<String>(), viewModel.itemIds())
    }

    @Test
    fun exercisesCanBeMovedAndRemoved() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.add("dip", "squat", "run")

        viewModel.onEvent(RoutineEditorEvent.MoveUp("run"))
        assertEquals(listOf("dip", "run", "squat"), viewModel.itemIds())

        viewModel.onEvent(RoutineEditorEvent.MoveDown("dip"))
        assertEquals(listOf("run", "dip", "squat"), viewModel.itemIds())

        viewModel.onEvent(RoutineEditorEvent.RemoveExercise("dip"))
        assertEquals(listOf("run", "squat"), viewModel.itemIds())
    }

    @Test
    fun movingPastTheEndsDoesNothingAndTheFlagsSayWhy() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.add("dip", "squat")

        viewModel.onEvent(RoutineEditorEvent.MoveUp("dip"))
        viewModel.onEvent(RoutineEditorEvent.MoveDown("squat"))

        assertEquals(listOf("dip", "squat"), viewModel.itemIds())
        assertEquals(listOf(false, true), viewModel.uiState.value.items.map { it.canMoveUp })
        assertEquals(listOf(true, false), viewModel.uiState.value.items.map { it.canMoveDown })
    }

    @Test
    fun setsStayWithinTheAllowedRange() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.add("dip")

        viewModel.onEvent(RoutineEditorEvent.SetsChanged("dip", 0))
        assertEquals(1, viewModel.uiState.value.items.single().sets)

        viewModel.onEvent(RoutineEditorEvent.SetsChanged("dip", 99))
        assertEquals(20, viewModel.uiState.value.items.single().sets)
    }

    @Test
    fun invalidRepRangeBlocksSaveAndShowsTheError() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day"))
        viewModel.add("bench_press")

        viewModel.onEvent(RoutineEditorEvent.MinRepsChanged("bench_press", "12"))
        viewModel.onEvent(RoutineEditorEvent.MaxRepsChanged("bench_press", "8"))

        assertEquals(RepRangeError.MinAboveMax, viewModel.uiState.value.items.single().repsError)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onEvent(RoutineEditorEvent.MaxRepsChanged("bench_press", "15"))

        assertNull(viewModel.uiState.value.items.single().repsError)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun invalidDurationBlocksSaveButEmptyDoesNot() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Cardio"))
        viewModel.add("run")
        assertTrue(viewModel.uiState.value.canSave)

        viewModel.onEvent(RoutineEditorEvent.DurationChanged("run", "0"))
        assertEquals(InputError.OutOfRange, viewModel.uiState.value.items.single().durationError)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onEvent(RoutineEditorEvent.DurationChanged("run", ""))
        assertNull(viewModel.uiState.value.items.single().durationError)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun savingCreatesTheRoutineWithTrimmedNameAndTargetsPerType() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("  Push day  "))
        viewModel.add("bench_press", "push_up", "run", "dip")
        viewModel.onEvent(RoutineEditorEvent.SetsChanged("bench_press", 4))
        viewModel.onEvent(RoutineEditorEvent.MinRepsChanged("bench_press", "8"))
        viewModel.onEvent(RoutineEditorEvent.MaxRepsChanged("bench_press", "12"))
        viewModel.onEvent(RoutineEditorEvent.MinRepsChanged("push_up", "15"))
        viewModel.onEvent(RoutineEditorEvent.DurationChanged("run", "1,5"))

        viewModel.onEvent(RoutineEditorEvent.Save)

        assertEquals("Push day", routines.routines.value.single().routine.name)
        assertEquals(
            listOf(
                RoutineItem("bench_press", SetTarget(4, 8, 12)),
                RoutineItem("push_up", SetTarget(3, 15, 15)),
                RoutineItem("run", SetTarget(3, durationSeconds = 90)),
                RoutineItem("dip", SetTarget(3)),
            ),
            savedItems(),
        )
        assertEquals(RoutineEditorResult.Saved, viewModel.uiState.value.result)
    }

    @Test
    fun fieldsThatDoNotFitTheExerciseTypeAreNotSaved() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Mixed"))
        viewModel.add("run", "bench_press")
        // Typed while the exercise had another type, say; the hidden field must not leak into the target
        viewModel.onEvent(RoutineEditorEvent.MinRepsChanged("run", "abc"))
        viewModel.onEvent(RoutineEditorEvent.DurationChanged("bench_press", "abc"))

        assertTrue(viewModel.uiState.value.canSave)
        viewModel.onEvent(RoutineEditorEvent.Save)

        assertEquals(listOf(RoutineItem("run", SetTarget(3)), RoutineItem("bench_press", SetTarget(3))), savedItems())
    }

    @Test
    fun doubleTapOnSaveCreatesOneRoutine() = runTest {
        val gate = CompletableDeferred<Unit>()
        routines.writeGate = gate
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day"))
        viewModel.add("dip")

        viewModel.onEvent(RoutineEditorEvent.Save)
        viewModel.onEvent(RoutineEditorEvent.Save)

        assertTrue(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.canSave)
        gate.complete(Unit)
        assertEquals(1, routines.routines.value.size)
    }

    @Test
    fun nameChecksMatchTheExerciseNameRules() = runTest {
        routines.createRoutine("Push day", listOf(item("dip")))
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(RoutineEditorEvent.NameChanged("push DAY"))
        assertEquals(NameError.Duplicate, viewModel.uiState.value.nameError)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onEvent(RoutineEditorEvent.NameChanged("x".repeat(ExerciseNameInput.MAX_LENGTH + 1)))
        assertEquals(NameError.TooLong, viewModel.uiState.value.nameError)
    }

    @Test
    fun nameTakenAtSaveTimeShowsTheErrorAndNoResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        routines.writeGate = gate
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day"))
        viewModel.add("dip")
        viewModel.onEvent(RoutineEditorEvent.Save)

        routines.writeGate = null
        routines.createRoutine("Push day", listOf(item("squat")))
        gate.complete(Unit)

        with(viewModel.uiState.value) {
            assertEquals(NameError.Duplicate, nameError)
            assertFalse(isSaving)
            assertNull(result)
        }

        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day 2"))
        assertNull(viewModel.uiState.value.nameError)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun deletedExercisesDisappearFromTheDraft() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(RoutineEditorEvent.NameChanged("Push day"))
        viewModel.add("dip", "squat")

        exercises.exercises.value = exercises.exercises.value.filterNot { it.id == "dip" }

        assertEquals(listOf("squat"), viewModel.itemIds())
        viewModel.onEvent(RoutineEditorEvent.Save)
        assertEquals(listOf("squat"), savedItems().map { it.exerciseId })
    }

    // Editing a saved routine

    private suspend fun savedRoutine(): String = routines.createRoutine(
        "Push day",
        listOf(item("bench_press", 4, 8, 12), item("push_up", 3, 15, 15), item("run", 1, durationSeconds = 90)),
    )!!

    @Test
    fun editingLoadsTheRoutineIntoTheDraft() = runTest {
        val id = savedRoutine()

        val viewModel = collecting(createViewModel(routineId = id))

        with(viewModel.uiState.value) {
            assertFalse(isLoading)
            assertEquals(EditorMode.EditRoutine, mode)
            assertEquals("Push day", name)
            assertEquals(listOf("bench_press", "push_up", "run"), items.map { it.exercise.id })
            assertEquals(listOf(4, 3, 1), items.map { it.sets })
            assertEquals(listOf("8", "15", ""), items.map { it.minReps })
            assertEquals(listOf("12", "", ""), items.map { it.maxReps })
            assertEquals(listOf("", "", "1.5"), items.map { it.duration })
            assertTrue(canSave)
        }
    }

    @Test
    fun savingAnEditReplacesNameAndPlanAndKeepsTheSameRoutine() = runTest {
        val id = savedRoutine()
        val viewModel = collecting(createViewModel(routineId = id))

        viewModel.onEvent(RoutineEditorEvent.NameChanged("Upper"))
        viewModel.onEvent(RoutineEditorEvent.RemoveExercise("push_up"))
        viewModel.onEvent(RoutineEditorEvent.SetsChanged("run", 2))
        viewModel.onEvent(RoutineEditorEvent.Save)

        assertEquals(id, routines.routines.value.single().routine.id)
        assertEquals("Upper", routines.routines.value.single().routine.name)
        assertEquals(
            listOf(RoutineItem("bench_press", SetTarget(4, 8, 12)), RoutineItem("run", SetTarget(2, durationSeconds = 90))),
            savedItems(),
        )
        assertEquals(RoutineEditorResult.Saved, viewModel.uiState.value.result)
    }

    @Test
    fun aRoutineMayKeepItsOwnName() = runTest {
        val id = savedRoutine()
        val viewModel = collecting(createViewModel(routineId = id))

        viewModel.onEvent(RoutineEditorEvent.NameChanged("PUSH DAY"))

        assertNull(viewModel.uiState.value.nameError)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun deleteAsksFirstAndThenRemovesTheRoutine() = runTest {
        val id = savedRoutine()
        val viewModel = collecting(createViewModel(routineId = id))

        viewModel.onEvent(RoutineEditorEvent.RequestDelete)
        assertTrue(viewModel.uiState.value.confirmingDelete)
        viewModel.onEvent(RoutineEditorEvent.DismissDelete)
        assertFalse(viewModel.uiState.value.confirmingDelete)
        assertEquals(1, routines.routines.value.size)

        viewModel.onEvent(RoutineEditorEvent.RequestDelete)
        viewModel.onEvent(RoutineEditorEvent.ConfirmDelete)

        assertEquals(emptyList<Any>(), routines.routines.value)
        assertEquals(RoutineEditorResult.Deleted, viewModel.uiState.value.result)
    }

    @Test
    fun aNewRoutineCannotBeDeleted() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(RoutineEditorEvent.RequestDelete)

        assertFalse(viewModel.uiState.value.confirmingDelete)
    }

    @Test
    fun anUnknownRoutineReportsNotFound() = runTest {
        val viewModel = collecting(createViewModel(routineId = "missing"))

        assertEquals(RoutineEditorResult.NotFound, viewModel.uiState.value.result)
    }

    // Editing the running workout

    @Test
    fun editingTheWorkoutLoadsItsPlanWithoutAName() = runTest {
        val id = savedRoutine()
        sessions.startSession(id)

        val viewModel = collecting(createViewModel(editsWorkout = true))

        with(viewModel.uiState.value) {
            assertEquals(EditorMode.EditWorkout, mode)
            assertEquals(listOf("bench_press", "push_up", "run"), items.map { it.exercise.id })
            assertNull(nameError)
            assertTrue(canSave)
        }
    }

    @Test
    fun savingTheWorkoutChangesItsPlanButNotTheRoutine() = runTest {
        val id = savedRoutine()
        sessions.startSession(id)
        val viewModel = collecting(createViewModel(editsWorkout = true))

        viewModel.onEvent(RoutineEditorEvent.RemoveExercise("bench_press"))
        viewModel.add("squat")
        viewModel.onEvent(RoutineEditorEvent.SetsChanged("squat", 5))
        viewModel.onEvent(RoutineEditorEvent.Save)

        assertEquals(RoutineEditorResult.Saved, viewModel.uiState.value.result)
        val plan = sessions.sessions.value.single().items
        assertEquals(listOf("push_up", "run", "squat"), plan.map { it.exerciseId })
        assertEquals(5, plan.last().target.sets)
        assertEquals(listOf("bench_press", "push_up", "run"), savedItems().map { it.exerciseId })
        assertEquals(4, savedItems().first().target.sets)
    }

    @Test
    fun theWorkoutCannotBeDeletedFromItsEditor() = runTest {
        sessions.startSession(savedRoutine())
        val viewModel = collecting(createViewModel(editsWorkout = true))

        viewModel.onEvent(RoutineEditorEvent.RequestDelete)

        assertFalse(viewModel.uiState.value.confirmingDelete)
    }

    @Test
    fun editingAWorkoutThatEndedReportsNotFound() = runTest {
        val viewModel = collecting(createViewModel(editsWorkout = true))

        assertEquals(RoutineEditorResult.NotFound, viewModel.uiState.value.result)
    }

    @Test
    fun editingTheWorkoutKeepsLoggedProgress() = runTest {
        sessions.startSession(savedRoutine())
        workouts.addSet("bench_press", WeightReps(8, 60.0))
        val viewModel = collecting(createViewModel(editsWorkout = true))

        viewModel.onEvent(RoutineEditorEvent.SetsChanged("bench_press", 6))
        viewModel.onEvent(RoutineEditorEvent.Save)

        assertEquals(1, workouts.sets.value.size)
        assertEquals(6, sessions.sessions.value.single().items.first().target.sets)
    }
}
