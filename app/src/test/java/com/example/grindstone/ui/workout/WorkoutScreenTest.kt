package com.example.grindstone.ui.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SetValue.Duration
import com.example.grindstone.data.SetValue.Reps
import com.example.grindstone.data.SetValue.WeightReps
import com.example.grindstone.data.SetTarget
import com.example.grindstone.testing.FakeExerciseRepository
import com.example.grindstone.testing.FakeRoutineRepository
import com.example.grindstone.testing.FakeSessionRepository
import com.example.grindstone.testing.FakeWorkoutRepository
import com.example.grindstone.testing.customExercise
import com.example.grindstone.testing.exercise
import com.example.grindstone.ui.theme.GrindstoneTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@RunWith(AndroidJUnit4::class)
// A tall screen keeps the whole LazyColumn composed, so list rows can be asserted directly
@Config(qualifiers = "w411dp-h1600dp")
class WorkoutScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val loadedState = WorkoutUiState(
        isLoading = false,
        exercises = SEEDED_EXERCISES,
        selectedExerciseId = "bench_press",
    )

    private fun setScreen(
        state: WorkoutUiState,
        onEvent: (WorkoutEvent) -> Unit = {},
        onCreateExercise: () -> Unit = {},
        onEditExercise: (String) -> Unit = {},
        onCreateRoutine: () -> Unit = {},
        onEditRoutine: (String) -> Unit = {},
        onEditActiveWorkout: () -> Unit = {},
    ) {
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) {
                WorkoutScreen(
                    state = state,
                    onEvent = onEvent,
                    onCreateExercise = onCreateExercise,
                    onEditExercise = onEditExercise,
                    onCreateRoutine = onCreateRoutine,
                    onEditRoutine = onEditRoutine,
                    onEditActiveWorkout = onEditActiveWorkout,
                )
            }
        }
    }

    @Test
    fun newExerciseChipCallsOnCreate() {
        var created = 0
        setScreen(loadedState, onCreateExercise = { created++ })

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()

        assertEquals(1, created)
    }

    @Test
    fun editButtonCallsOnEditWithSelectedId() {
        val edited = mutableListOf<String>()
        setScreen(loadedState, onEditExercise = edited::add)

        composeRule.onNodeWithContentDescription("Edit Bench Press").performClick()

        assertEquals(listOf("bench_press"), edited)
    }

    @Test
    fun showsTitleExercisesAndEmptyState() {
        setScreen(loadedState)

        composeRule.onNodeWithText("Grindstone").assertIsDisplayed()
        composeRule.onNodeWithText("Leg Press").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("bench_press")).assertIsSelected()
        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertIsDisplayed()
    }

    @Test
    fun noEmptyStateWhileLoading() {
        setScreen(WorkoutUiState())

        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertDoesNotExist()
    }

    @Test
    fun addButtonFollowsValidity() {
        setScreen(loadedState.copy(canAddSet = false))
        composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON).assertIsNotEnabled()
    }

    @Test
    fun addButtonIsEnabledForValidInputAndSendsEvent() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(loadedState.copy(repsInput = "5", weightInput = "60", canAddSet = true), events::add)

        composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON).assertIsEnabled().performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.AddSet), events)
    }

    @Test
    fun showsInlineValidationMessages() {
        setScreen(loadedState.copy(repsError = InputError.OutOfRange, weightError = InputError.TooManyDecimals))

        composeRule.onNodeWithText("Reps must be from 1 to 999").assertIsDisplayed()
        composeRule.onNodeWithText("Use at most 2 decimal places").assertIsDisplayed()
    }

    @Test
    fun showsPrimaryAndSecondaryMusclesOfSelection() {
        setScreen(loadedState)

        composeRule.onNodeWithText("Primary: Chest · Secondary: Shoulders, Triceps").assertIsDisplayed()
    }

    @Test
    fun omitsSecondaryWhenThereIsNone() {
        val plank = customExercise("plank", ExerciseType.STRETCHING, primary = Muscle.ABS)
        setScreen(loadedState.copy(exercises = SEEDED_EXERCISES + plank, selectedExerciseId = "plank"))

        composeRule.onNodeWithText("Primary: Abs").assertIsDisplayed()
    }

    @Test
    fun showsOnlyTheFieldsOfTheSelectedType() {
        val exercises = SEEDED_EXERCISES +
            customExercise("push_up", ExerciseType.REPS) +
            customExercise("run", ExerciseType.CARDIO)
        var state by mutableStateOf(loadedState.copy(exercises = exercises, selectedExerciseId = "push_up"))
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) { WorkoutScreen(state = state, onEvent = {}, onCreateExercise = {}, onEditExercise = {}, onCreateRoutine = {}, onEditRoutine = {}, onEditActiveWorkout = {}) }
        }

        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.DURATION_INPUT).assertDoesNotExist()

        composeRule.runOnIdle { state = state.copy(selectedExerciseId = "run") }

        composeRule.onNodeWithTag(WorkoutTestTags.DURATION_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).assertDoesNotExist()

        composeRule.runOnIdle { state = state.copy(selectedExerciseId = "bench_press") }

        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.DURATION_INPUT).assertDoesNotExist()
    }

    @Test
    fun showsDurationValidationMessage() {
        var state by mutableStateOf(
            loadedState.copy(
                exercises = SEEDED_EXERCISES + customExercise("run", ExerciseType.CARDIO),
                selectedExerciseId = "run",
                durationError = InputError.OutOfRange,
            ),
        )
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) { WorkoutScreen(state = state, onEvent = {}, onCreateExercise = {}, onEditExercise = {}, onCreateRoutine = {}, onEditRoutine = {}, onEditActiveWorkout = {}) }
        }

        composeRule.onNodeWithText("Minutes must be more than 0 and at most 600").assertIsDisplayed()

        composeRule.runOnIdle { state = state.copy(durationError = InputError.TooManyDecimals) }

        composeRule.onNodeWithText("Use at most 1 decimal place").assertIsDisplayed()
    }

    @Test
    fun showsDayHeadersAndSetRowsAndSendsDelete() {
        val events = mutableListOf<WorkoutEvent>()
        val today = LocalDate.of(2026, 10, 7)
        setScreen(
            loadedState.copy(
                days = listOf(
                    DayGroup(today, listOf(LoggedSet("s2", exercise("squat"), WeightReps(5, 102.5), LocalTime.of(18, 42)))),
                    DayGroup(today.minusDays(1), listOf(LoggedSet("s1", exercise("dip"), WeightReps(10, 0.0), LocalTime.of(7, 5)))),
                ),
            ),
            events::add,
        )

        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.dayHeader(today)).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.dayHeader(today.minusDays(1))).assertIsDisplayed()
        composeRule.onNodeWithText("5 × 102.5 kg").assertIsDisplayed()
        composeRule.onNodeWithText("10 × 0 kg").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Delete set: Squat, 5 × 102.5 kg").performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.DeleteSet("s2")), events)
    }

    @Test
    fun rendersEachSetValueKind() {
        val pushUp = customExercise("push_up", ExerciseType.REPS, name = "Push-up")
        val plank = customExercise("plank", ExerciseType.STRETCHING, name = "Plank")
        setScreen(
            loadedState.copy(
                days = listOf(
                    DayGroup(
                        LocalDate.of(2026, 10, 7),
                        listOf(
                            LoggedSet("a", pushUp, Reps(10), LocalTime.of(9, 0)),
                            LoggedSet("b", pushUp, Reps(1), LocalTime.of(8, 0)),
                            LoggedSet("c", plank, Duration(90), LocalTime.of(7, 0)),
                        ),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText("10 reps").assertIsDisplayed()
        composeRule.onNodeWithText("1 rep").assertIsDisplayed()
        composeRule.onNodeWithText("1.5 min").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "de-rDE-w411dp-h1600dp")
    fun weightUsesTheLocaleDecimalSeparator() {
        setScreen(
            loadedState.copy(
                days = listOf(
                    DayGroup(LocalDate.of(2026, 10, 7), listOf(LoggedSet("s", exercise("squat"), WeightReps(5, 102.5), LocalTime.NOON))),
                ),
            ),
        )

        composeRule.onNodeWithText("5 × 102,5 kg").assertIsDisplayed()
    }

    @Test
    fun selectingAChipSendsEvent() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(loadedState, events::add)

        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("deadlift")).performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.SelectExercise("deadlift")), events)
    }

    private val push = RoutineSummary("r1", "Push day", 2)
    private val plan = ActiveWorkout(
        sessionId = "w1",
        name = "Push day",
        items = listOf(
            PlanItem(exercise("bench_press"), SetTarget(3, 8, 12), setsDone = 3),
            PlanItem(exercise("dip"), SetTarget(2), setsDone = 1),
        ),
    )

    @Test
    fun pickerToggleSendsTheChosenMode() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(loadedState, events::add)

        composeRule.onNodeWithTag(WorkoutTestTags.PICKER_MODE_EXERCISES).assertIsSelected()
        composeRule.onNodeWithTag(WorkoutTestTags.PICKER_MODE_ROUTINES).performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.SelectPickerMode(PickerMode.Routines)), events)
    }

    @Test
    fun exercisesModeHidesTheRoutinePicker() {
        setScreen(loadedState.copy(routines = listOf(push)))

        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("squat")).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("r1")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.NEW_ROUTINE_CHIP).assertDoesNotExist()
    }

    @Test
    fun routinesModeListsRoutinesInsteadOfExerciseChips() {
        setScreen(loadedState.copy(pickerMode = PickerMode.Routines, routines = listOf(push)))

        composeRule.onNodeWithTag(WorkoutTestTags.PICKER_MODE_ROUTINES).assertIsSelected()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("squat")).assertDoesNotExist()
        composeRule.onNodeWithText("Push day").assertIsDisplayed()
        composeRule.onNodeWithText("2 exercises").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.SELECTED_EXERCISE_NAME).assertIsDisplayed()
    }

    @Test
    fun routinesModeWithoutRoutinesShowsAHint() {
        setScreen(loadedState.copy(pickerMode = PickerMode.Routines))

        composeRule.onNodeWithTag(WorkoutTestTags.ROUTINES_EMPTY).assertIsDisplayed()
    }

    @Test
    fun tappingARoutineStartsIt() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(loadedState.copy(pickerMode = PickerMode.Routines, routines = listOf(push)), events::add)

        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("r1")).performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.StartRoutine("r1")), events)
    }

    @Test
    fun routineEditAndNewButtonsCallTheirCallbacks() {
        val edited = mutableListOf<String>()
        var created = 0
        setScreen(
            loadedState.copy(pickerMode = PickerMode.Routines, routines = listOf(push)),
            onCreateRoutine = { created++ },
            onEditRoutine = edited::add,
        )

        composeRule.onNodeWithContentDescription("Edit Push day").performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.NEW_ROUTINE_CHIP).performClick()

        assertEquals(listOf("r1"), edited)
        assertEquals(1, created)
    }

    @Test
    fun noPlanCardWithoutAnActiveWorkout() {
        setScreen(loadedState)

        composeRule.onNodeWithTag(WorkoutTestTags.PLAN_CARD).assertDoesNotExist()
    }

    @Test
    fun planCardShowsProgressTargetsAndTheSelection() {
        setScreen(loadedState.copy(activeWorkout = plan, selectedExerciseId = "dip"))

        composeRule.onNodeWithTag(WorkoutTestTags.PLAN_CARD).assertIsDisplayed()
        composeRule.onNodeWithText("3/3 sets · 8–12 reps").assertIsDisplayed()
        composeRule.onNodeWithText("1/2 sets").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("dip")).assertIsSelected()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("bench_press")).assertIsNotSelected()
        composeRule.onNodeWithContentDescription("Done").assertIsDisplayed()
    }

    @Test
    fun planCardShowsExactRepsAndDurations() {
        val run = customExercise("run", ExerciseType.CARDIO, name = "Run")
        val workout = ActiveWorkout(
            "w1",
            "Cardio",
            listOf(
                PlanItem(exercise("squat"), SetTarget(1, 5, 5), setsDone = 0),
                PlanItem(run, SetTarget(1, durationSeconds = 600), setsDone = 0),
            ),
        )
        setScreen(loadedState.copy(exercises = SEEDED_EXERCISES + run, activeWorkout = workout))

        composeRule.onNodeWithText("0/1 set · 5 reps").assertIsDisplayed()
        composeRule.onNodeWithText("0/1 set · 10 min").assertIsDisplayed()
    }

    @Test
    fun tappingAPlanRowSelectsItsExercise() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(loadedState.copy(activeWorkout = plan), events::add)

        composeRule.onNodeWithTag(WorkoutTestTags.planRow("dip")).performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.SelectExercise("dip")), events)
    }

    @Test
    fun finishAndEditWorkoutButtonsWork() {
        val events = mutableListOf<WorkoutEvent>()
        var edited = 0
        setScreen(loadedState.copy(activeWorkout = plan), events::add, onEditActiveWorkout = { edited++ })

        composeRule.onNodeWithTag(WorkoutTestTags.FINISH_WORKOUT_BUTTON).performClick()
        composeRule.onNodeWithContentDescription("Edit the plan of Push day").performClick()

        assertEquals(listOf<WorkoutEvent>(WorkoutEvent.FinishWorkout), events)
        assertEquals(1, edited)
    }

    @Test
    fun logShowsTheWorkoutStartedDelimiterBetweenSets() {
        val today = LocalDate.of(2026, 10, 7)
        setScreen(
            loadedState.copy(
                days = listOf(
                    DayGroup(
                        today,
                        listOf(
                            LoggedSet("s2", exercise("dip"), WeightReps(8, 0.0), LocalTime.of(18, 30)),
                            WorkoutMarker("w1", "Push day", LocalTime.of(18, 2)),
                            LoggedSet("s1", exercise("squat"), WeightReps(5, 100.0), LocalTime.of(9, 0)),
                        ),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithTag(WorkoutTestTags.workoutMarker("w1")).assertIsDisplayed()
        // The time format depends on the JDK's locale data, so build the expectation with the same formatter
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(LocalTime.of(18, 2))
        composeRule.onNodeWithText("Push day started $time").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("s2")).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("s1")).assertIsDisplayed()
    }

    @Test
    fun aDayWithOnlyAMarkerStillGetsItsHeaderAndNoEmptyState() {
        val today = LocalDate.of(2026, 10, 7)
        setScreen(loadedState.copy(days = listOf(DayGroup(today, listOf(WorkoutMarker("w1", "Push day", LocalTime.NOON))))))

        composeRule.onNodeWithTag(WorkoutTestTags.dayHeader(today)).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertDoesNotExist()
    }

    @Test
    fun replaceDialogNamesBothWorkoutsAndSendsItsChoice() {
        val events = mutableListOf<WorkoutEvent>()
        setScreen(
            loadedState.copy(
                routines = listOf(push, RoutineSummary("r2", "Leg day", 1)),
                activeWorkout = plan,
                confirmingReplaceRoutineId = "r2",
            ),
            events::add,
        )

        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Push day is still running. Starting Leg day ends it.").assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_CONFIRM_BUTTON).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_DISMISS_BUTTON).performClick()

        assertEquals(listOf(WorkoutEvent.ConfirmReplace, WorkoutEvent.DismissReplace), events)
    }

    @Test
    fun noReplaceDialogByDefault() {
        setScreen(loadedState.copy(activeWorkout = plan))

        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_DIALOG).assertDoesNotExist()
    }

    private fun manySets(): List<DayGroup> = (0 until 5).map { d ->
        DayGroup(
            LocalDate.of(2026, 10, 7).minusDays(d.toLong()),
            (0 until 6).map { i -> LoggedSet("s$d-$i", exercise("squat"), WeightReps(5, 100.0), LocalTime.of(18, i)) },
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp")
    fun swipingTheListReachesTheOldestSet() {
        setScreen(loadedState.copy(days = manySets()))

        repeat(15) { composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).performTouchInput { swipeUp() } }

        composeRule.onNodeWithTag(WorkoutTestTags.setRow("s4-5")).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp")
    fun draggingTheListClosesTheKeyboardByDroppingFocus() {
        setScreen(loadedState.copy(days = manySets()))
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).performClick().assertIsFocused()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).performTouchInput { swipeUp() }
        // The swipe scrolled the field out of the list, bring it back to read its focus
        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).performScrollToNode(hasTestTag(WorkoutTestTags.REPS_INPUT))

        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assertIsNotFocused()
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp")
    fun tappingAFieldKeepsItsFocus() {
        setScreen(loadedState.copy(days = manySets()))

        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).assertIsFocused()
    }

    /** Whole screen on a real ViewModel with fakes: type, add, see, delete */
    @Test
    fun endToEndAddAndDeleteASet() {
        val workouts = FakeWorkoutRepository(nowMillis = Instant.parse("2026-10-07T18:00:00Z").toEpochMilli())
        val routines = FakeRoutineRepository()
        val viewModel = WorkoutViewModel(
            FakeExerciseRepository(),
            workouts,
            routines,
            FakeSessionRepository(routines, workouts),
            Clock.fixed(Instant.parse("2026-10-07T18:00:00Z"), ZoneOffset.UTC),
            SavedStateHandle(),
        )
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) { WorkoutRoute(viewModel, onCreateExercise = {}, onEditExercise = {}, onCreateRoutine = {}, onEditRoutine = {}, onEditActiveWorkout = {}) }
        }
        val addButton = composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON)

        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertIsDisplayed()
        addButton.assertIsNotEnabled()

        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("overhead_press")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).performTextInput("6")
        addButton.assertIsNotEnabled()
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).performTextInput("42,5")
        addButton.assertIsEnabled().performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.dayHeader(LocalDate.of(2026, 10, 7))).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertIsDisplayed()
        composeRule.onNodeWithText("6 × 42.5 kg").assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.deleteSet("set-1")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.EMPTY_STATE).assertIsDisplayed()
    }
}
