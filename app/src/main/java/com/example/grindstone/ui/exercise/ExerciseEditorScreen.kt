package com.example.grindstone.ui.exercise

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grindstone.R
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.ui.theme.GrindstoneTheme
import com.example.grindstone.ui.workout.exerciseNameRes

object ExerciseEditorTestTags {
    const val CLOSE_BUTTON = "editor_close_button"
    const val TITLE = "editor_title"
    const val NAME_INPUT = "editor_name_input"
    const val SAVE_BUTTON = "editor_save_button"
    const val DELETE_BUTTON = "editor_delete_button"
    const val DELETE_CONFIRM_BUTTON = "editor_delete_confirm_button"
    const val DELETE_DISMISS_BUTTON = "editor_delete_dismiss_button"
    const val TYPE_LOCKED_HINT = "editor_type_locked_hint"
    const val LOADING = "editor_loading"
    fun type(type: ExerciseType) = "editor_type_$type"
    fun primaryMuscle(muscle: Muscle) = "editor_primary_$muscle"
    fun secondaryMuscle(muscle: Muscle) = "editor_secondary_$muscle"
}

/** Stateful entry point: reports the result once and otherwise renders the stateless screen */
@Composable
fun ExerciseEditorRoute(
    viewModel: ExerciseEditorViewModel = hiltViewModel(),
    onClose: () -> Unit,
    onResult: (EditorResult) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.result) { state.result?.let(onResult) }
    ExerciseEditorScreen(state = state, onEvent = viewModel::onEvent, onClose = onClose)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseEditorScreen(
    state: ExerciseEditorUiState,
    onEvent: (ExerciseEditorEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEditing = state.exerciseId != null
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (isEditing) R.string.edit_exercise_title else R.string.new_exercise),
                        modifier = Modifier.testTag(ExerciseEditorTestTags.TITLE),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag(ExerciseEditorTestTags.CLOSE_BUTTON),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.close_editor_description),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag(ExerciseEditorTestTags.LOADING))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NameField(state, onEvent)
                TypeSection(state, onEvent)
                PrimaryMuscleSection(state, onEvent)
                SecondaryMusclesSection(state, onEvent)
                Button(
                    onClick = { onEvent(ExerciseEditorEvent.Save) },
                    enabled = state.canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(ExerciseEditorTestTags.SAVE_BUTTON),
                ) {
                    Text(stringResource(R.string.save_exercise))
                }
                if (isEditing) {
                    OutlinedButton(
                        onClick = { onEvent(ExerciseEditorEvent.RequestDelete) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(ExerciseEditorTestTags.DELETE_BUTTON),
                    ) {
                        Text(stringResource(R.string.delete_exercise))
                    }
                }
            }
        }
        if (state.confirmingDelete) DeleteDialog(state, onEvent)
    }
}

@Composable
private fun DeleteDialog(state: ExerciseEditorUiState, onEvent: (ExerciseEditorEvent) -> Unit) {
    val name = displayedName(state)
    AlertDialog(
        onDismissRequest = { onEvent(ExerciseEditorEvent.DismissDelete) },
        title = {
            Text(
                if (state.setCount == 0) {
                    stringResource(R.string.delete_exercise_confirm, name)
                } else {
                    pluralStringResource(R.plurals.delete_exercise_confirm_with_sets, state.setCount, name, state.setCount)
                },
            )
        },
        text = { Text(stringResource(R.string.delete_exercise_irreversible)) },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ExerciseEditorEvent.ConfirmDelete) },
                modifier = Modifier.testTag(ExerciseEditorTestTags.DELETE_CONFIRM_BUTTON),
            ) {
                Text(stringResource(R.string.delete_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(ExerciseEditorEvent.DismissDelete) },
                modifier = Modifier.testTag(ExerciseEditorTestTags.DELETE_DISMISS_BUTTON),
            ) {
                Text(stringResource(R.string.delete_dismiss))
            }
        },
    )
}

/** The translated seeded name until the user types, else what is in the field */
@Composable
private fun displayedName(state: ExerciseEditorUiState): String =
    if (state.usesTranslatedName) {
        state.exerciseId?.let { exerciseNameRes(it) }?.let { stringResource(it) }.orEmpty()
    } else {
        state.name
    }

@Composable
private fun NameField(state: ExerciseEditorUiState, onEvent: (ExerciseEditorEvent) -> Unit) {
    OutlinedTextField(
        value = displayedName(state),
        onValueChange = { onEvent(ExerciseEditorEvent.NameChanged(it)) },
        label = { Text(stringResource(R.string.exercise_name_label)) },
        isError = state.nameError != null,
        supportingText = state.nameError?.let { error -> { Text(nameErrorText(error)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ExerciseEditorTestTags.NAME_INPUT),
    )
}

@Composable
private fun nameErrorText(error: NameError): String = when (error) {
    NameError.Empty -> stringResource(R.string.exercise_name_error_empty)
    NameError.Duplicate -> stringResource(R.string.exercise_name_error_duplicate)
    NameError.TooLong -> pluralStringResource(
        R.plurals.exercise_name_error_too_long,
        ExerciseNameInput.MAX_LENGTH,
        ExerciseNameInput.MAX_LENGTH,
    )
}

@Composable
private fun Heading(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun TypeSection(state: ExerciseEditorUiState, onEvent: (ExerciseEditorEvent) -> Unit) {
    Column {
        Heading(R.string.exercise_type_heading)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExerciseType.entries.forEach { type ->
                FilterChip(
                    selected = type == state.type,
                    onClick = { onEvent(ExerciseEditorEvent.TypeSelected(type)) },
                    enabled = !state.typeLocked,
                    label = { Text(stringResource(exerciseTypeNameRes(type))) },
                    modifier = Modifier.testTag(ExerciseEditorTestTags.type(type)),
                )
            }
        }
        if (state.typeLocked) {
            Text(
                text = stringResource(R.string.type_locked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ExerciseEditorTestTags.TYPE_LOCKED_HINT),
            )
        }
    }
}

@Composable
private fun PrimaryMuscleSection(state: ExerciseEditorUiState, onEvent: (ExerciseEditorEvent) -> Unit) {
    Column {
        Heading(R.string.primary_muscle_heading)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muscle.entries.forEach { muscle ->
                FilterChip(
                    selected = muscle == state.primaryMuscle,
                    onClick = { onEvent(ExerciseEditorEvent.PrimaryMuscleSelected(muscle)) },
                    label = { Text(stringResource(muscleNameRes(muscle))) },
                    modifier = Modifier.testTag(ExerciseEditorTestTags.primaryMuscle(muscle)),
                )
            }
        }
    }
}

@Composable
private fun SecondaryMusclesSection(state: ExerciseEditorUiState, onEvent: (ExerciseEditorEvent) -> Unit) {
    Column {
        Heading(R.string.secondary_muscles_heading)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muscle.entries.forEach { muscle ->
                FilterChip(
                    selected = muscle in state.secondaryMuscles,
                    onClick = { onEvent(ExerciseEditorEvent.SecondaryMuscleToggled(muscle)) },
                    enabled = muscle != state.primaryMuscle,
                    label = { Text(stringResource(muscleNameRes(muscle))) },
                    modifier = Modifier.testTag(ExerciseEditorTestTags.secondaryMuscle(muscle)),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExerciseEditorEditPreview() {
    GrindstoneTheme(dynamicColor = false) {
        ExerciseEditorScreen(
            state = ExerciseEditorUiState(
                exerciseId = "squat",
                usesTranslatedName = true,
                primaryMuscle = Muscle.QUADS,
                secondaryMuscles = setOf(Muscle.GLUTES, Muscle.HAMSTRINGS),
                typeLocked = true,
                setCount = 3,
                canSave = true,
            ),
            onEvent = {},
            onClose = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExerciseEditorScreenPreview() {
    GrindstoneTheme(dynamicColor = false) {
        ExerciseEditorScreen(
            state = ExerciseEditorUiState(
                name = "Plank",
                type = ExerciseType.STRETCHING,
                primaryMuscle = Muscle.ABS,
                secondaryMuscles = setOf(Muscle.OBLIQUES, Muscle.LOWER_BACK),
                canSave = true,
            ),
            onEvent = {},
            onClose = {},
        )
    }
}
