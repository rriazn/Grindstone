package com.example.grindstone.testing

import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SetValue
import com.example.grindstone.data.WorkoutRepository
import com.example.grindstone.data.WorkoutSet
import com.example.grindstone.data.of
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** A seeded exercise by its stable id */
fun exercise(id: String) = SEEDED_EXERCISES.single { it.id == id }

fun customExercise(
    id: String,
    type: ExerciseType,
    name: String = id,
    primary: Muscle = Muscle.QUADS,
    secondary: Set<Muscle> = emptySet(),
    position: Int = 100,
) = Exercise(id, position, name, type, primary, secondary)

/** In-memory [ExerciseRepository] with the same contract as the Room implementation */
class FakeExerciseRepository(
    exercises: List<Exercise> = SEEDED_EXERCISES,
    private val workouts: FakeWorkoutRepository? = null,
) : ExerciseRepository {
    val exercises = MutableStateFlow(exercises)

    /** When set, creating and updating wait for it, so tests can interleave other writes */
    var writeGate: CompletableDeferred<Unit>? = null
    private var nextId = 0

    override fun observeExercises(): Flow<List<Exercise>> = exercises

    override suspend fun createExercise(
        name: String,
        type: ExerciseType,
        primaryMuscle: Muscle,
        secondaryMuscles: Set<Muscle>,
    ): String? {
        require(name.isNotBlank())
        require(primaryMuscle !in secondaryMuscles)
        writeGate?.await()
        if (isTaken(name, exceptId = null)) return null
        val id = "exercise-${++nextId}"
        val position = (exercises.value.maxOfOrNull { it.position } ?: -1) + 1
        exercises.update { it + Exercise(id, position, name, type, primaryMuscle, secondaryMuscles) }
        return id
    }

    override suspend fun updateExercise(exercise: Exercise): Boolean {
        require(exercise.name == null || exercise.name.isNotBlank())
        require(exercise.primaryMuscle !in exercise.secondaryMuscles)
        writeGate?.await()
        if (exercise.name != null && isTaken(exercise.name, exceptId = exercise.id)) return false
        exercises.update { all -> all.map { if (it.id == exercise.id) exercise else it } }
        return true
    }

    override suspend fun deleteExercise(id: String) {
        exercises.update { all -> all.filterNot { it.id == id } }
        workouts?.sets?.update { all -> all.filterNot { it.exerciseId == id } }
    }

    private fun isTaken(name: String, exceptId: String?) =
        exercises.value.any { it.id != exceptId && it.name.equals(name, ignoreCase = true) }
}

/** In-memory [WorkoutRepository] with the same ordering contract as the Room implementation */
class FakeWorkoutRepository(var nowMillis: Long = 0) : WorkoutRepository {
    val sets = MutableStateFlow<List<WorkoutSet>>(emptyList())
    private var nextId = 0

    override fun observeSets(): Flow<List<WorkoutSet>> = sets.map { all ->
        all.sortedWith(compareByDescending<WorkoutSet> { it.createdAt }.thenByDescending { it.id })
    }

    override suspend fun addSet(exerciseId: String, value: SetValue) {
        sets.update { it + WorkoutSet.of("set-${++nextId}", exerciseId, value, nowMillis) }
    }

    override suspend fun deleteSet(id: String) {
        sets.update { all -> all.filterNot { it.id == id } }
    }
}
