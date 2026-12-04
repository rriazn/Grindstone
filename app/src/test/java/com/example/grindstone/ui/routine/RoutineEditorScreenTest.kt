package com.example.grindstone.ui.routine

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.testing.customExercise
import com.example.grindstone.testing.exercise
import com.example.grindstone.ui.exercise.NameError
import com.example.grindstone.ui.theme.GrindstoneTheme
import com.example.grindstone.ui.workout.InputError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// A tall screen keeps the whole column composed, so every row can be asserted directly
@Config(qualifiers = "w411dp-h1600dp")
class RoutineEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val bench = exercise("bench_press")
    private val run = customExercise("run", ExerciseType.CARDIO, name = "Run")
    private val pushUp = customExercise("push_up", ExerciseType.REPS, name = "Push-up")

    private fun editable(
        exercise: Exercise,
        sets: Int = 3,
        minReps: String = "",
        maxReps: String = "",
        duration: String = "",
        repsError: RepRangeError? = null,
        durationError: InputError? = null,
        canMoveUp: Boolean = true,
        canMoveDown: Boolean = true,
    ) = EditableItem(exercise, sets, minReps, maxReps, duration, repsError, durationError, canMoveUp, canMoveDown)

    private val editing = RoutineEditorUiState(
        mode = EditorMode.EditRoutine,
        name = "Push day",
        items = listOf(editable(bench, canMoveUp = false)),
        canSave = true,
    )

    private fun setScreen(
        state: RoutineEditorUiState,
        onEvent: (RoutineEditorEvent) -> Unit = {},
        onClose: () -> Unit = {},
    ) {
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) {
                RoutineEditorScreen(state = state, onEvent = onEvent, onClose = onClose)
            }
        }
    }

    @Test
    fun newRoutineShowsNameFieldHintAndNoDelete() {
        setScreen(RoutineEditorUiState())

        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("New routine")
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.EMPTY_HINT).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.SAVE_BUTTON).assertIsNotEnabled()
    }

    @Test
    fun editingARoutineShowsDeleteAndTheItems() {
        setScreen(editing)

        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("Edit routine")
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.item("bench_press")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.EMPTY_HINT).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.SAVE_BUTTON).assertIsEnabled()
    }

    @Test
    fun editingAWorkoutHasNeitherNameNorDelete() {
        setScreen(editing.copy(mode = EditorMode.EditWorkout))

        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("Edit workout")
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).assertDoesNotExist()
    }

    @Test
    fun loadingShowsOnlyTheSpinner() {
        setScreen(RoutineEditorUiState(isLoading = true, mode = EditorMode.EditRoutine))

        composeRule.onNodeWithTag(RoutineEditorTestTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).assertDoesNotExist()
    }

    @Test
    fun closeAndSaveSendTheirCalls() {
        val events = mutableListOf<RoutineEditorEvent>()
        var closed = 0
        setScreen(editing, events::add, onClose = { closed++ })

        composeRule.onNodeWithTag(RoutineEditorTestTags.SAVE_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.CLOSE_BUTTON).performClick()

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.Save), events)
        assertEquals(1, closed)
    }

    @Test
    fun typingTheNameSendsIt() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(RoutineEditorUiState(), events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).performTextInput("Legs")

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.NameChanged("Legs")), events)
    }

    @Test
    fun showsNameErrors() {
        setScreen(RoutineEditorUiState(name = "Push", nameError = NameError.Duplicate))
        composeRule.onNodeWithText("You already have a routine with this name").assertIsDisplayed()
    }

    @Test
    fun repExercisesShowRepFieldsAndTimedOnesShowDuration() {
        setScreen(
            editing.copy(items = listOf(editable(bench), editable(pushUp), editable(run))),
        )

        composeRule.onNodeWithTag(RoutineEditorTestTags.minReps("bench_press")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.maxReps("bench_press")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.minReps("push_up")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.duration("bench_press")).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.duration("run")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.minReps("run")).assertDoesNotExist()
    }

    @Test
    fun fieldsSendTheirEvents() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing.copy(items = listOf(editable(bench), editable(run))), events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.minReps("bench_press")).performTextInput("8")
        composeRule.onNodeWithTag(RoutineEditorTestTags.maxReps("bench_press")).performTextInput("12")
        composeRule.onNodeWithTag(RoutineEditorTestTags.duration("run")).performTextInput("10")

        // The state is static here, so the controlled fields also report snapping back to empty
        listOf(
            RoutineEditorEvent.MinRepsChanged("bench_press", "8"),
            RoutineEditorEvent.MaxRepsChanged("bench_press", "12"),
            RoutineEditorEvent.DurationChanged("run", "10"),
        ).forEach { assertTrue("$it was not sent", it in events) }
    }

    @Test
    fun setsStepperShowsTheCountAndSendsTheNewOne() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing.copy(items = listOf(editable(bench, sets = 3))), events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.sets("bench_press")).assertTextEquals("3 sets")
        composeRule.onNodeWithTag(RoutineEditorTestTags.moreSets("bench_press")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.fewerSets("bench_press")).performClick()

        assertEquals(
            listOf(
                RoutineEditorEvent.SetsChanged("bench_press", 4),
                RoutineEditorEvent.SetsChanged("bench_press", 2),
            ),
            events,
        )
    }

    @Test
    fun setsStepperStopsAtTheLimits() {
        setScreen(editing.copy(items = listOf(editable(bench, sets = 1), editable(pushUp, sets = 20))))

        composeRule.onNodeWithTag(RoutineEditorTestTags.sets("bench_press")).assertTextEquals("1 set")
        composeRule.onNodeWithTag(RoutineEditorTestTags.fewerSets("bench_press")).assertIsNotEnabled()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moreSets("push_up")).assertIsNotEnabled()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moreSets("bench_press")).assertIsEnabled()
    }

    @Test
    fun moveAndRemoveButtonsSendEventsAndRespectTheEnds() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(
            editing.copy(items = listOf(editable(bench, canMoveUp = false), editable(pushUp, canMoveDown = false))),
            events::add,
        )

        composeRule.onNodeWithTag(RoutineEditorTestTags.moveUp("bench_press")).assertIsNotEnabled()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moveDown("push_up")).assertIsNotEnabled()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moveDown("bench_press")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moveUp("push_up")).performClick()
        composeRule.onNodeWithContentDescription("Remove Push-up from the list").performClick()

        assertEquals(
            listOf(
                RoutineEditorEvent.MoveDown("bench_press"),
                RoutineEditorEvent.MoveUp("push_up"),
                RoutineEditorEvent.RemoveExercise("push_up"),
            ),
            events,
        )
    }

    @Test
    fun showsRepAndDurationErrors() {
        setScreen(
            editing.copy(
                items = listOf(
                    editable(bench, repsError = RepRangeError.MinAboveMax),
                    editable(run, durationError = InputError.OutOfRange),
                ),
            ),
        )

        composeRule.onNodeWithTag(RoutineEditorTestTags.repsError("bench_press")).assertTextEquals("Min can't be above max")
        composeRule.onNodeWithText("Minutes must be more than 0 and at most 600").assertIsDisplayed()
    }

    @Test
    fun showsEachRepError() {
        setScreen(
            editing.copy(
                items = listOf(
                    editable(bench, repsError = RepRangeError.NotANumber),
                    editable(pushUp, repsError = RepRangeError.OutOfRange),
                ),
            ),
        )

        composeRule.onNodeWithTag(RoutineEditorTestTags.repsError("bench_press")).assertTextEquals("Enter whole numbers")
        composeRule.onNodeWithTag(RoutineEditorTestTags.repsError("push_up")).assertTextEquals("Reps must be from 1 to 999")
    }

    @Test
    fun addExerciseOpensThePickerWhichListsTheAvailableOnes() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing.copy(choosingExercise = true, availableExercises = SEEDED_EXERCISES.drop(1)), events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.PICKER_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.pickExercise("bench_press")).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.pickExercise("squat")).performClick()

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.AddExercise("squat")), events)
    }

    @Test
    fun addExerciseButtonRequestsThePicker() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing, events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.PICKER_DIALOG).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.ADD_EXERCISE_BUTTON).performClick()

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.RequestAddExercise), events)
    }

    @Test
    fun pickerWithNothingLeftSaysSoAndCanBeCancelled() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing.copy(choosingExercise = true, availableExercises = emptyList()), events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.PICKER_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.PICKER_CANCEL).performClick()

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.DismissAddExercise), events)
    }

    @Test
    fun deleteFlowNamesTheRoutineAndSendsItsChoice() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing.copy(confirmingDelete = true), events::add)

        composeRule.onNodeWithText("Delete Push day?").assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_CONFIRM_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_DISMISS_BUTTON).performClick()

        assertEquals(listOf(RoutineEditorEvent.ConfirmDelete, RoutineEditorEvent.DismissDelete), events)
    }

    @Test
    fun deleteButtonRequestsConfirmation() {
        val events = mutableListOf<RoutineEditorEvent>()
        setScreen(editing, events::add)

        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).performClick()

        assertEquals(listOf<RoutineEditorEvent>(RoutineEditorEvent.RequestDelete), events)
    }
}
