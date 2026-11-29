package com.example.grindstone.ui.exercise

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.ui.theme.GrindstoneTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// A tall screen keeps all chips composed and visible, so they can be clicked directly
@Config(qualifiers = "w411dp-h1600dp")
class ExerciseEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setScreen(
        state: ExerciseEditorUiState = ExerciseEditorUiState(),
        onEvent: (ExerciseEditorEvent) -> Unit = {},
    ) {
        composeRule.setContent {
            GrindstoneTheme(dynamicColor = false) {
                ExerciseEditorScreen(state = state, onEvent = onEvent, onClose = {})
            }
        }
    }

    @Test
    fun chipsAndFieldsSendEvents() {
        val events = mutableListOf<ExerciseEditorEvent>()
        setScreen(onEvent = events::add)

        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).performTextInput("Plank")
        composeRule.onNodeWithTag(ExerciseEditorTestTags.type(ExerciseType.STRETCHING)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.primaryMuscle(Muscle.ABS)).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.secondaryMuscle(Muscle.OBLIQUES)).performClick()

        assertEquals(
            listOf(
                ExerciseEditorEvent.NameChanged("Plank"),
                ExerciseEditorEvent.TypeSelected(ExerciseType.STRETCHING),
                ExerciseEditorEvent.PrimaryMuscleSelected(Muscle.ABS),
                ExerciseEditorEvent.SecondaryMuscleToggled(Muscle.OBLIQUES),
            ),
            events,
        )
    }

    @Test
    fun secondaryChipOfPrimaryIsDisabled() {
        setScreen(ExerciseEditorUiState(primaryMuscle = Muscle.ABS))

        composeRule.onNodeWithTag(ExerciseEditorTestTags.secondaryMuscle(Muscle.ABS)).assertIsNotEnabled()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.secondaryMuscle(Muscle.OBLIQUES)).assertIsEnabled()
    }

    @Test
    fun saveFollowsCanSave() {
        val events = mutableListOf<ExerciseEditorEvent>()
        setScreen(ExerciseEditorUiState(canSave = false), events::add)
        composeRule.onNodeWithTag(ExerciseEditorTestTags.SAVE_BUTTON).assertIsNotEnabled()
    }

    @Test
    fun saveSendsEventWhenEnabled() {
        val events = mutableListOf<ExerciseEditorEvent>()
        setScreen(ExerciseEditorUiState(canSave = true), events::add)

        composeRule.onNodeWithTag(ExerciseEditorTestTags.SAVE_BUTTON).assertIsEnabled().performClick()

        assertEquals(listOf<ExerciseEditorEvent>(ExerciseEditorEvent.Save), events)
    }

    @Test
    fun showsNameErrors() {
        setScreen(ExerciseEditorUiState(nameError = NameError.Duplicate))
        composeRule.onNodeWithText("You already have an exercise with this name").assertIsDisplayed()
    }

    @Test
    fun showsTooLongNameError() {
        setScreen(ExerciseEditorUiState(nameError = NameError.TooLong))
        composeRule.onNodeWithText("Use at most 40 characters").assertIsDisplayed()
    }

    @Test
    fun createModeHasNoDeleteButton() {
        setScreen()

        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_BUTTON).assertDoesNotExist()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertTextEquals("New exercise")
    }

    @Test
    fun editModeShowsTranslatedNameAndDeleteButton() {
        val events = mutableListOf<ExerciseEditorEvent>()
        setScreen(ExerciseEditorUiState(exerciseId = "squat", usesTranslatedName = true), events::add)

        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).assert(hasText("Squat"))
        composeRule.onNodeWithTag(ExerciseEditorTestTags.TITLE).assertTextEquals("Edit exercise")
        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_BUTTON).performClick()

        assertEquals(listOf<ExerciseEditorEvent>(ExerciseEditorEvent.RequestDelete), events)
    }

    @Test
    fun loadingHidesTheForm() {
        setScreen(ExerciseEditorUiState(isLoading = true, exerciseId = "squat"))

        composeRule.onNodeWithTag(ExerciseEditorTestTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.NAME_INPUT).assertDoesNotExist()
    }

    @Test
    fun lockedTypeChipsAreDisabledWithHint() {
        setScreen(ExerciseEditorUiState(exerciseId = "squat", typeLocked = true))

        ExerciseType.entries.forEach { type ->
            composeRule.onNodeWithTag(ExerciseEditorTestTags.type(type)).assertIsNotEnabled()
        }
        composeRule.onNodeWithText("The type can't change once sets are logged").assertIsDisplayed()
    }

    @Test
    fun deleteDialogShowsSetCountAndSendsChoice() {
        val events = mutableListOf<ExerciseEditorEvent>()
        setScreen(
            ExerciseEditorUiState(exerciseId = "squat", usesTranslatedName = true, setCount = 3, confirmingDelete = true),
            events::add,
        )

        composeRule.onNodeWithText("Delete Squat and its 3 logged sets?").assertIsDisplayed()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_DISMISS_BUTTON).performClick()
        composeRule.onNodeWithTag(ExerciseEditorTestTags.DELETE_CONFIRM_BUTTON).performClick()

        assertEquals(
            listOf(ExerciseEditorEvent.DismissDelete, ExerciseEditorEvent.ConfirmDelete),
            events,
        )
    }

    @Test
    fun deleteDialogWithoutSets() {
        setScreen(
            ExerciseEditorUiState(exerciseId = "squat", usesTranslatedName = true, setCount = 0, confirmingDelete = true),
        )

        composeRule.onNodeWithText("Delete Squat?").assertIsDisplayed()
    }
}
