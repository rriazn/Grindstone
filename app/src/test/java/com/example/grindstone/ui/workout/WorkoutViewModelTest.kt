package com.example.grindstone.ui.workout

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SetValue.Duration
import com.example.grindstone.data.SetValue.Reps
import com.example.grindstone.data.SetValue.WeightReps
import com.example.grindstone.data.WorkoutSet
import com.example.grindstone.data.of
import com.example.grindstone.testing.FakeExerciseRepository
import com.example.grindstone.testing.FakeRoutineRepository
import com.example.grindstone.testing.FakeSessionRepository
import com.example.grindstone.testing.FakeWorkoutRepository
import com.example.grindstone.testing.MainDispatcherRule
import com.example.grindstone.testing.customExercise
import com.example.grindstone.testing.exercise
import com.example.grindstone.testing.item
import com.example.grindstone.data.SetTarget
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
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Europe/Berlin")
    private val clock = Clock.fixed(Instant.parse("2026-10-07T16:00:00Z"), zone)
    private val exercises = FakeExerciseRepository()
    private val workouts = FakeWorkoutRepository(nowMillis = clock.millis())
    private val routines = FakeRoutineRepository()
    private val sessions = FakeSessionRepository(routines, workouts)
    private val savedState = SavedStateHandle()

    private fun createViewModel() = WorkoutViewModel(exercises, workouts, routines, sessions, clock, savedState)

    /** Keeps uiState subscribed (it uses WhileSubscribed) so `.value` stays current */
    private fun TestScope.collecting(viewModel: WorkoutViewModel) = viewModel.also {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.uiState.collect() }
    }

    @Test
    fun startsLoadingThenShowsExercisesWithFirstSelectedAndEmptyLog() = runTest {
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        viewModel.uiState.test {
            val loaded = expectMostRecentItem()
            assertFalse(loaded.isLoading)
            assertEquals(SEEDED_EXERCISES, loaded.exercises)
            assertEquals("bench_press", loaded.selectedExerciseId)
            assertEquals(emptyList<DayGroup>(), loaded.days)
            assertFalse(loaded.canAddSet)
        }
    }

    @Test
    fun eachEventEmitsANewState() = runTest {
        val viewModel = createViewModel()

        viewModel.uiState.test {
            expectMostRecentItem()
            viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
            assertEquals("5", awaitItem().repsInput)
            viewModel.onEvent(WorkoutEvent.WeightChanged("50"))
            assertTrue(awaitItem().canAddSet)
            viewModel.onEvent(WorkoutEvent.AddSet)
            assertEquals(1, awaitItem().days.size)
        }
    }

    @Test
    fun selectingAnExerciseUpdatesSelection() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.SelectExercise("deadlift"))

        assertEquals("deadlift", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun selectionSurvivesViewModelRecreationViaSavedState() = runTest {
        createViewModel().onEvent(WorkoutEvent.SelectExercise("dip"))

        val recreated = collecting(createViewModel())

        assertEquals("dip", recreated.uiState.value.selectedExerciseId)
    }

    @Test
    fun unknownSavedSelectionFallsBackToFirstExercise() = runTest {
        savedState[WorkoutViewModel.KEY_SELECTED_EXERCISE] = "removed_exercise"

        val viewModel = collecting(createViewModel())

        assertEquals("bench_press", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun emptyInputsDisableAddWithoutShowingErrors() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.RepsChanged(""))
        viewModel.onEvent(WorkoutEvent.WeightChanged(""))

        with(viewModel.uiState.value) {
            assertNull(repsError)
            assertNull(weightError)
            assertFalse(canAddSet)
        }
    }

    @Test
    fun invalidInputsShowErrorsAndDisableAdd() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.RepsChanged("0"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("abc"))

        with(viewModel.uiState.value) {
            assertEquals("0", repsInput)
            assertEquals("abc", weightInput)
            assertEquals(InputError.OutOfRange, repsError)
            assertEquals(InputError.NotANumber, weightError)
            assertFalse(canAddSet)
        }
    }

    @Test
    fun oneValidFieldIsNotEnoughToAdd() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))

        assertNull(viewModel.uiState.value.repsError)
        assertFalse(viewModel.uiState.value.canAddSet)
    }

    @Test
    fun fixingInputClearsErrorAndEnablesAdd() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("62,555"))
        assertEquals(InputError.TooManyDecimals, viewModel.uiState.value.weightError)

        viewModel.onEvent(WorkoutEvent.WeightChanged("62,5"))

        assertNull(viewModel.uiState.value.weightError)
        assertTrue(viewModel.uiState.value.canAddSet)
    }

    @Test
    fun addSetStoresSelectedExerciseAndParsedValuesAndKeepsInputs() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("102,5"))

        viewModel.onEvent(WorkoutEvent.AddSet)

        assertEquals(
            listOf(WorkoutSet.of("set-1", "squat", WeightReps(5, 102.5), clock.millis())),
            workouts.sets.value,
        )
        with(viewModel.uiState.value) {
            assertEquals(
                listOf(DayGroup(LocalDate.of(2026, 10, 7), listOf(LoggedSet("set-1", exercise("squat"), WeightReps(5, 102.5), LocalTime.of(18, 0))))),
                days,
            )
            assertEquals("5", repsInput)
            assertEquals("102,5", weightInput)
        }
    }

    @Test
    fun addSetWithInvalidInputDoesNothing() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("1001"))

        viewModel.onEvent(WorkoutEvent.AddSet)

        assertEquals(emptyList<WorkoutSet>(), workouts.sets.value)
    }

    @Test
    fun deleteSetRemovesIt() = runTest {
        workouts.sets.value = listOf(set("a", "2026-10-07T10:00:00Z"), set("b", "2026-10-07T11:00:00Z"))
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.DeleteSet("b"))

        assertEquals(listOf("a"), viewModel.uiState.value.days.flatMap { day -> day.sets.map { it.id } })
    }

    @Test
    fun setsAreGroupedByLocalDayNewestFirst() = runTest {
        workouts.sets.value = listOf(
            set("mon-morning", "2026-10-05T06:00:00Z"),
            set("mon-evening", "2026-10-05T18:00:00Z"),
            // 22:30 UTC is already Wednesday 00:30 in Berlin
            set("wed-midnight", "2026-10-06T22:30:00Z"),
            set("tue", "2026-10-06T12:00:00Z"),
        )

        val viewModel = collecting(createViewModel())

        assertEquals(
            listOf(
                LocalDate.of(2026, 10, 7) to listOf("wed-midnight"),
                LocalDate.of(2026, 10, 6) to listOf("tue"),
                LocalDate.of(2026, 10, 5) to listOf("mon-evening", "mon-morning"),
            ),
            viewModel.uiState.value.days.map { day -> day.date to day.sets.map { it.id } },
        )
        assertEquals(LocalTime.of(0, 30), viewModel.uiState.value.days.first().sets.single().time)
    }

    @Test
    fun loggedSetsSurviveViewModelRecreation() = runTest {
        val first = collecting(createViewModel())
        first.onEvent(WorkoutEvent.RepsChanged("8"))
        first.onEvent(WorkoutEvent.WeightChanged("60"))
        first.onEvent(WorkoutEvent.AddSet)

        val recreated = collecting(createViewModel())

        assertEquals(listOf("set-1"), recreated.uiState.value.days.flatMap { day -> day.sets.map { it.id } })
    }

    @Test
    fun removedSelectionFallsBackToFirst() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))

        exercises.exercises.value = SEEDED_EXERCISES.filterNot { it.id == "squat" }

        assertEquals("bench_press", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun noExercisesLeftMeansNothingSelected() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("60"))

        exercises.exercises.value = emptyList()

        assertNull(viewModel.uiState.value.selectedExerciseId)
        assertFalse(viewModel.uiState.value.canAddSet)
    }

    private fun addCustomExercises() {
        exercises.exercises.value = SEEDED_EXERCISES +
            customExercise("run", ExerciseType.CARDIO) +
            customExercise("push_up", ExerciseType.REPS)
    }

    @Test
    fun repsOnlyExerciseAddsWithRepsAlone() = runTest {
        addCustomExercises()
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("push_up"))

        viewModel.onEvent(WorkoutEvent.RepsChanged("12"))

        assertTrue(viewModel.uiState.value.canAddSet)
        viewModel.onEvent(WorkoutEvent.AddSet)
        assertEquals(
            listOf(WorkoutSet.of("set-1", "push_up", Reps(12), clock.millis())),
            workouts.sets.value,
        )
    }

    @Test
    fun cardioExerciseAddsDurationInSeconds() = runTest {
        addCustomExercises()
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("run"))
        viewModel.onEvent(WorkoutEvent.DurationChanged("20,5"))

        viewModel.onEvent(WorkoutEvent.AddSet)

        assertEquals(
            listOf(WorkoutSet.of("set-1", "run", Duration(1230), clock.millis())),
            workouts.sets.value,
        )
    }

    @Test
    fun hiddenFieldsNeitherBlockNorFeedAdd() = runTest {
        addCustomExercises()
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("abc"))

        viewModel.onEvent(WorkoutEvent.SelectExercise("run"))
        assertFalse(viewModel.uiState.value.canAddSet)

        viewModel.onEvent(WorkoutEvent.DurationChanged("10"))
        assertTrue(viewModel.uiState.value.canAddSet)
        viewModel.onEvent(WorkoutEvent.AddSet)
        assertEquals(
            listOf(WorkoutSet.of("set-1", "run", Duration(600), clock.millis())),
            workouts.sets.value,
        )
    }

    @Test
    fun inputsSurviveSwitchingTypes() = runTest {
        addCustomExercises()
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))
        viewModel.onEvent(WorkoutEvent.RepsChanged("5"))
        viewModel.onEvent(WorkoutEvent.WeightChanged("60"))

        viewModel.onEvent(WorkoutEvent.SelectExercise("run"))
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))

        with(viewModel.uiState.value) {
            assertEquals("5", repsInput)
            assertEquals("60", weightInput)
            assertTrue(canAddSet)
        }
    }

    @Test
    fun durationErrorIsShownButEmptyIsNot() = runTest {
        addCustomExercises()
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("run"))

        viewModel.onEvent(WorkoutEvent.DurationChanged("0"))
        assertEquals(InputError.OutOfRange, viewModel.uiState.value.durationError)

        viewModel.onEvent(WorkoutEvent.DurationChanged(""))
        assertNull(viewModel.uiState.value.durationError)
    }

    private fun entryIds(viewModel: WorkoutViewModel) = viewModel.uiState.value.days.flatMap { day ->
        day.entries.map { entry ->
            when (entry) {
                is LoggedSet -> entry.id
                is WorkoutMarker -> "marker"
            }
        }
    }

    @Test
    fun routinesShowAsSummaries() = runTest {
        routines.createRoutine("Push day", listOf(item("bench_press"), item("dip")))

        val viewModel = collecting(createViewModel())

        assertEquals(listOf(RoutineSummary("routine-1", "Push day", 2)), viewModel.uiState.value.routines)
        assertNull(viewModel.uiState.value.activeWorkout)
    }

    @Test
    fun pickerModeDefaultsToExercisesAndSurvivesRecreation() = runTest {
        val viewModel = collecting(createViewModel())
        assertEquals(PickerMode.Exercises, viewModel.uiState.value.pickerMode)

        viewModel.onEvent(WorkoutEvent.SelectPickerMode(PickerMode.Routines))

        assertEquals(PickerMode.Routines, viewModel.uiState.value.pickerMode)
        assertEquals(PickerMode.Routines, collecting(createViewModel()).uiState.value.pickerMode)
    }

    @Test
    fun startingARoutineLoadsItsPlanAndSelectsTheFirstExercise() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 2), item("bench_press", 3, 8, 12)))!!
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        with(viewModel.uiState.value) {
            assertEquals("dip", selectedExerciseId)
            assertEquals("Push day", activeWorkout?.name)
            assertEquals(listOf("dip" to 0, "bench_press" to 0), activeWorkout?.items?.map { it.exercise.id to it.setsDone })
            assertEquals(SetTarget(3, 8, 12), activeWorkout?.items?.get(1)?.target)
        }
    }

    @Test
    fun startingAnUnknownRoutineDoesNothing() = runTest {
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.StartRoutine("missing"))

        assertNull(viewModel.uiState.value.activeWorkout)
        assertEquals("bench_press", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun startingPutsAMarkerIntoTheLogEvenBeforeAnySet() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        val viewModel = collecting(createViewModel())

        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        assertEquals(
            listOf(DayGroup(LocalDate.of(2026, 10, 7), listOf(WorkoutMarker("session-1", "Push day", LocalTime.of(18, 0))))),
            viewModel.uiState.value.days,
        )
    }

    @Test
    fun progressCountsOnlySetsLoggedSinceTheStart() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 3), item("bench_press", 3)))!!
        workouts.addSet("dip", WeightReps(8, 0.0))
        workouts.nowMillis += 60_000
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        workouts.addSet("dip", WeightReps(8, 0.0))
        workouts.addSet("squat", WeightReps(5, 100.0))

        assertEquals(
            listOf("dip" to 1, "bench_press" to 0),
            viewModel.uiState.value.activeWorkout?.items?.map { it.exercise.id to it.setsDone },
        )
    }

    @Test
    fun theMarkerSitsBetweenTheSetsOfTheWorkoutAndTheEarlierOnes() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        workouts.addSet("squat", WeightReps(5, 100.0))
        workouts.nowMillis += 60_000
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        workouts.addSet("dip", WeightReps(8, 0.0))

        assertEquals(listOf("set-2", "marker", "set-1"), entryIds(viewModel))
    }

    @Test
    fun aSetLoggedTheInstantTheWorkoutStartsStaysAboveItsMarker() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        workouts.addSet("dip", WeightReps(8, 0.0))

        assertEquals(listOf("set-1", "marker"), entryIds(viewModel))
    }

    @Test
    fun startingWhileAWorkoutRunsAsksBeforeReplacingIt() = runTest {
        val push = routines.createRoutine("Push day", listOf(item("dip")))!!
        val pull = routines.createRoutine("Pull day", listOf(item("pull_up")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(push))

        viewModel.onEvent(WorkoutEvent.StartRoutine(pull))

        assertEquals(pull, viewModel.uiState.value.confirmingReplaceRoutineId)
        assertEquals("Push day", viewModel.uiState.value.activeWorkout?.name)

        viewModel.onEvent(WorkoutEvent.DismissReplace)

        assertNull(viewModel.uiState.value.confirmingReplaceRoutineId)
        assertEquals("Push day", viewModel.uiState.value.activeWorkout?.name)

        viewModel.onEvent(WorkoutEvent.StartRoutine(pull))
        viewModel.onEvent(WorkoutEvent.ConfirmReplace)

        assertNull(viewModel.uiState.value.confirmingReplaceRoutineId)
        assertEquals("Pull day", viewModel.uiState.value.activeWorkout?.name)
        assertEquals("pull_up", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun replacingKeepsTheMarkerOfAWorkoutThatHadSets() = runTest {
        val push = routines.createRoutine("Push day", listOf(item("dip")))!!
        val pull = routines.createRoutine("Pull day", listOf(item("pull_up")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(push))
        workouts.nowMillis += 60_000
        workouts.addSet("dip", WeightReps(8, 0.0))
        workouts.nowMillis += 60_000

        viewModel.onEvent(WorkoutEvent.StartRoutine(pull))
        viewModel.onEvent(WorkoutEvent.ConfirmReplace)

        assertEquals(listOf("marker", "set-1", "marker"), entryIds(viewModel))
        assertEquals(
            listOf("Pull day", "Push day"),
            viewModel.uiState.value.days.flatMap { day -> day.entries.filterIsInstance<WorkoutMarker>().map { it.routineName } },
        )
    }

    @Test
    fun finishingEndsTheWorkoutAndKeepsItsMarkerWhenSetsWereLogged() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))
        workouts.addSet("dip", WeightReps(8, 0.0))

        viewModel.onEvent(WorkoutEvent.FinishWorkout)

        assertNull(viewModel.uiState.value.activeWorkout)
        assertEquals(listOf("set-1", "marker"), entryIds(viewModel))
    }

    @Test
    fun finishingAWorkoutWithoutSetsLeavesNoMarker() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        viewModel.onEvent(WorkoutEvent.FinishWorkout)

        assertNull(viewModel.uiState.value.activeWorkout)
        assertEquals(emptyList<DayGroup>(), viewModel.uiState.value.days)
    }

    @Test
    fun theRunningWorkoutSurvivesViewModelRecreation() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip")))!!
        collecting(createViewModel()).onEvent(WorkoutEvent.StartRoutine(id))

        val recreated = collecting(createViewModel())

        assertEquals("Push day", recreated.uiState.value.activeWorkout?.name)
    }

    @Test
    fun planRowsOfADeletedExerciseDisappear() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip"), item("bench_press")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        exercises.exercises.value = SEEDED_EXERCISES.filterNot { it.id == "dip" }

        assertEquals(listOf("bench_press"), viewModel.uiState.value.activeWorkout?.items?.map { it.exercise.id })
    }

    @Test
    fun aRoutineDeletedWhileAskingToReplaceCancelsTheQuestion() = runTest {
        val push = routines.createRoutine("Push day", listOf(item("dip")))!!
        val pull = routines.createRoutine("Pull day", listOf(item("pull_up")))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(push))
        viewModel.onEvent(WorkoutEvent.StartRoutine(pull))

        routines.deleteRoutine(pull)

        assertNull(viewModel.uiState.value.confirmingReplaceRoutineId)
    }

    private fun WorkoutViewModel.logSet() {
        onEvent(WorkoutEvent.RepsChanged("5"))
        onEvent(WorkoutEvent.WeightChanged("60"))
        onEvent(WorkoutEvent.AddSet)
    }

    @Test
    fun loggingTheLastSetOfAnExerciseSelectsTheNextOpenOne() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 2), item("squat", 1), item("deadlift", 1)))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))

        viewModel.logSet()
        assertEquals("dip", viewModel.uiState.value.selectedExerciseId)

        viewModel.logSet()
        assertEquals("squat", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun advancingSkipsExercisesThatAreAlreadyFinished() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 1), item("squat", 1), item("deadlift", 1)))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))
        viewModel.logSet()
        viewModel.onEvent(WorkoutEvent.SelectExercise("dip"))

        viewModel.logSet()

        assertEquals("deadlift", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun finishingTheLastExerciseGoesBackToTheFirstOpenOne() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 1), item("squat", 1), item("deadlift", 1)))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))
        viewModel.onEvent(WorkoutEvent.SelectExercise("deadlift"))

        viewModel.logSet()

        assertEquals("dip", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun theSelectionStaysOnceTheWholePlanIsDone() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 1), item("squat", 1)))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))
        viewModel.logSet()
        viewModel.logSet()
        assertEquals("squat", viewModel.uiState.value.selectedExerciseId)

        viewModel.logSet()

        assertEquals("squat", viewModel.uiState.value.selectedExerciseId)
        assertTrue(viewModel.uiState.value.activeWorkout!!.items.all { it.isDone })
    }

    @Test
    fun loggingWithoutAWorkoutNeverMovesTheSelection() = runTest {
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.SelectExercise("squat"))

        viewModel.logSet()

        assertEquals("squat", viewModel.uiState.value.selectedExerciseId)
    }

    @Test
    fun loggingAnExerciseOutsideThePlanKeepsTheSelection() = runTest {
        val id = routines.createRoutine("Push day", listOf(item("dip", 1), item("squat", 1)))!!
        val viewModel = collecting(createViewModel())
        viewModel.onEvent(WorkoutEvent.StartRoutine(id))
        viewModel.onEvent(WorkoutEvent.SelectExercise("deadlift"))

        viewModel.logSet()

        assertEquals("deadlift", viewModel.uiState.value.selectedExerciseId)
    }

    private fun set(id: String, instant: String) =
        WorkoutSet.of(id, "bench_press", WeightReps(8, 60.0), Instant.parse(instant).toEpochMilli())
}
