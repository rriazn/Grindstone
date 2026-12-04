package com.example.grindstone.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.testing.FakeExerciseRepository
import com.example.grindstone.testing.FakeRoutineRepository
import com.example.grindstone.testing.FakeSessionRepository
import com.example.grindstone.testing.FakeWorkoutRepository
import com.example.grindstone.testing.item
import com.example.grindstone.ui.exercise.ExerciseEditorTestTags
import com.example.grindstone.ui.exercise.ExerciseEditorViewModel
import com.example.grindstone.ui.routine.RoutineEditorTestTags
import com.example.grindstone.ui.routine.RoutineEditorViewModel
import com.example.grindstone.ui.theme.GrindstoneTheme
import com.example.grindstone.ui.workout.WorkoutTestTags
import com.example.grindstone.ui.workout.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@RunWith(AndroidJUnit4::class)
// A tall screen keeps the whole LazyColumn composed, so list rows can be asserted directly
@Config(qualifiers = "w411dp-h1600dp")
class GrindstoneNavHostTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val now = Instant.parse("2026-10-07T18:00:00Z")
    private val workouts = FakeWorkoutRepository(nowMillis = now.toEpochMilli())
    private val exercises = FakeExerciseRepository(workouts = workouts)
    private val routines = FakeRoutineRepository()
    private val sessions = FakeSessionRepository(routines, workouts)

    /** ViewModels are built on fakes but scoped per back stack entry, like Hilt does */
    private fun launch() {
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) {
                GrindstoneNavHost(
                    workoutViewModel = {
                        viewModel {
                            WorkoutViewModel(
                                exercises,
                                workouts,
                                routines,
                                sessions,
                                Clock.fixed(now, ZoneOffset.UTC),
                                createSavedStateHandle(),
                            )
                        }
                    },
                    editorViewModel = {
                        viewModel { ExerciseEditorViewModel(exercises, workouts, createSavedStateHandle()) }
                    },
                    routineEditorViewModel = {
                        viewModel { RoutineEditorViewModel(exercises, routines, sessions, createSavedStateHandle()) }
                    },
                )
            }
        }
    }

    private fun pressSystemBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun startsOnTheLog() {
        launch()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
    }

    @Test
    fun newExerciseOpensTheEditorAndCloseReturns() {
        launch()

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertTextEquals("New exercise")
        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertDoesNotExist()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.CLOSE_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
    }

    @Test
    fun systemBackReturnsToTheLogKeepingItsState() {
        launch()
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).performTextInput("5")
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("deadlift")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertIsDisplayed()
        pressSystemBack()

        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assert(hasText("5"))
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("deadlift")).assertIsSelected()
    }

    @Test
    fun endToEndCreateStretchAndLogIt() {
        launch()

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).performTextInput("Plank")
        composeRule.onNodeWithTag(ExerciseEditorTestTags.type(ExerciseType.STRETCHING)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.primaryMuscle(Muscle.ABS)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.secondaryMuscle(Muscle.OBLIQUES)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.SAVE_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("exercise-1")).assertIsSelected()
        composeRule.onNodeWithText("Primary: Abs · Secondary: Obliques").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.DURATION_INPUT).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).assertDoesNotExist()

        composeRule.onNodeWithTag(WorkoutTestTags.DURATION_INPUT).performTextInput("1,5")
        composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertIsDisplayed()
        composeRule.onNodeWithText("1.5 min").assertIsDisplayed()
    }

    @Test
    fun leavingDiscardsTheDraft() {
        launch()
        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).performTextInput("Draft")

        pressSystemBack()
        composeRule.onNodeWithTag(WorkoutTestTags.NEW_EXERCISE_CHIP).performClick()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).assert(
            SemanticsMatcher("has empty text") {
                it.config.getOrNull(SemanticsProperties.EditableText)?.text == ""
            },
        )
    }

    @Test
    fun editButtonOpensTheEditorInEditMode() {
        launch()

        composeRule.onNodeWithContentDescription("Edit Bench Press").performClick()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertTextEquals("Edit exercise")
    }

    @Test
    fun endToEndEditThenDeleteAnExercise() {
        launch()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("squat")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).performTextInput("5")
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).performTextInput("100")
        composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.EDIT_EXERCISE_BUTTON).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.secondaryMuscle(Muscle.ADDUCTORS)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.SAVE_BUTTON).performClick()

        composeRule.onNodeWithText("Primary: Quads · Secondary: Lower back, Glutes, Hamstrings, Adductors")
            .assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.EDIT_EXERCISE_BUTTON).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.type(ExerciseType.CARDIO)).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_BUTTON).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_CONFIRM_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("squat")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("bench_press")).assertIsSelected()
    }

    @Test
    fun editingOneExerciseThenAnotherShowsTheSecond() {
        launch()
        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("squat")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.EDIT_EXERCISE_BUTTON).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertTextEquals("Edit exercise")
        pressSystemBack()

        composeRule.onNodeWithTag(WorkoutTestTags.exerciseChip("dip")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.EDIT_EXERCISE_BUTTON).performClick()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).assert(hasText("Dip"))
        composeRule.onNodeWithTag(ExerciseEditorTestTags.primaryMuscle(Muscle.TRICEPS)).assertIsSelected()
    }

    private fun seedPushRoutine() = runBlocking {
        routines.createRoutine("Push day", listOf(item("dip", sets = 2), item("bench_press", sets = 3, minReps = 8, maxReps = 12)))
    }

    private fun openRoutines() {
        composeRule.onNodeWithTag(WorkoutTestTags.PICKER_MODE_ROUTINES).performClick()
    }

    @Test
    fun endToEndCreateARoutine() {
        launch()
        openRoutines()

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_ROUTINE_CHIP).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("New routine")
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).performTextInput("Push day")
        composeRule.onNodeWithTag(RoutineEditorTestTags.ADD_EXERCISE_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.pickExercise("dip")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moreSets("dip")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.SAVE_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).assertIsDisplayed()
        composeRule.onNodeWithText("Push day").assertIsDisplayed()
        assertEquals(listOf("dip" to 4), routines.routines.value.single().items.map { it.exerciseId to it.target.sets })
    }

    @Test
    fun closingTheRoutineEditorReturnsWithoutSaving() {
        launch()
        openRoutines()

        composeRule.onNodeWithTag(WorkoutTestTags.NEW_ROUTINE_CHIP).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).performTextInput("Draft")
        composeRule.onNodeWithTag(RoutineEditorTestTags.CLOSE_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.PICKER_MODE_ROUTINES).assertIsSelected()
        assertEquals(emptyList<Any>(), routines.routines.value)
    }

    @Test
    fun endToEndStartARoutineLogASetAndFinish() {
        seedPushRoutine()
        launch()
        openRoutines()

        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.PLAN_CARD).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("dip")).assertIsSelected()
        composeRule.onNodeWithText("0/2 sets").assertIsDisplayed()
        composeRule.onNodeWithText("0/3 sets · 8–12 reps").assertIsDisplayed()
        val started = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(LocalTime.of(18, 0))
        composeRule.onNodeWithText("Push day started $started", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.REPS_INPUT).performTextInput("8")
        composeRule.onNodeWithTag(WorkoutTestTags.WEIGHT_INPUT).performTextInput("0")
        composeRule.onNodeWithTag(WorkoutTestTags.ADD_SET_BUTTON).performClick()

        composeRule.onNodeWithText("1/2 sets").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.setRow("set-1")).assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.FINISH_WORKOUT_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.PLAN_CARD).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.workoutMarker("session-1")).assertIsDisplayed()
    }

    @Test
    fun startingASecondRoutineAsksBeforeReplacing() {
        seedPushRoutine()
        runBlocking { routines.createRoutine("Pull day", listOf(item("pull_up"))) }
        launch()
        openRoutines()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-2")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_DISMISS_BUTTON).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("dip")).assertIsDisplayed()

        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-2")).performClick()
        composeRule.onNodeWithTag(WorkoutTestTags.REPLACE_CONFIRM_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.planRow("pull_up")).assertIsSelected()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("dip")).assertDoesNotExist()
    }

    @Test
    fun editingTheWorkoutChangesItsPlanButNotTheRoutine() {
        seedPushRoutine()
        launch()
        openRoutines()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.EDIT_WORKOUT_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("Edit workout")
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).assertDoesNotExist()
        composeRule.onNodeWithTag(RoutineEditorTestTags.moreSets("dip")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.remove("bench_press")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.SAVE_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
        composeRule.onNodeWithText("0/3 sets").assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.planRow("bench_press")).assertDoesNotExist()
        assertEquals(
            listOf("dip" to 2, "bench_press" to 3),
            routines.routines.value.single().items.map { it.exerciseId to it.target.sets },
        )
    }

    @Test
    fun endToEndEditThenDeleteARoutine() {
        seedPushRoutine()
        launch()
        openRoutines()

        composeRule.onNodeWithTag(WorkoutTestTags.editRoutine("routine-1")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.TITLE).assertTextEquals("Edit routine")
        composeRule.onNodeWithTag(RoutineEditorTestTags.NAME_INPUT).assert(hasText("Push day"))
        composeRule.onNodeWithTag(RoutineEditorTestTags.item("bench_press")).assertIsDisplayed()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_CONFIRM_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.SET_LIST).assertIsDisplayed()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.ROUTINES_EMPTY).assertIsDisplayed()
    }

    @Test
    fun aDeletedRoutineKeepsItsWorkoutRunning() {
        seedPushRoutine()
        launch()
        openRoutines()
        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.editRoutine("routine-1")).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_BUTTON).performClick()
        composeRule.onNodeWithTag(RoutineEditorTestTags.DELETE_CONFIRM_BUTTON).performClick()

        composeRule.onNodeWithTag(WorkoutTestTags.routineRow("routine-1")).assertDoesNotExist()
        composeRule.onNodeWithTag(WorkoutTestTags.PLAN_CARD).assertIsDisplayed()
    }
}
