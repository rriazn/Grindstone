package com.example.grindstone.data

import com.example.grindstone.di.IoDispatcher
import android.database.sqlite.SQLiteConstraintException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

interface ExerciseRepository {
    fun observeExercises(): Flow<List<Exercise>>

    /** Appends a new exercise; returns its id, or null if the name is taken (ignoring case) */
    suspend fun createExercise(
        name: String,
        type: ExerciseType,
        primaryMuscle: Muscle,
        secondaryMuscles: Set<Muscle>,
    ): String?

    /** Replaces the stored exercise with the same id; false if another exercise has the name */
    suspend fun updateExercise(exercise: Exercise): Boolean

    /** Deletes the exercise and, by cascade, all of its sets */
    suspend fun deleteExercise(id: String)
}

interface WorkoutRepository {
    /** All sets, newest first */
    fun observeSets(): Flow<List<WorkoutSet>>

    suspend fun addSet(exerciseId: String, value: SetValue)

    suspend fun deleteSet(id: String)
}

fun interface IdGenerator {
    fun newId(): String
}

class RoomExerciseRepository @Inject constructor(
    private val dao: ExerciseDao,
    private val idGenerator: IdGenerator,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExerciseRepository {
    override fun observeExercises(): Flow<List<Exercise>> = dao.observeAll()

    override suspend fun createExercise(
        name: String,
        type: ExerciseType,
        primaryMuscle: Muscle,
        secondaryMuscles: Set<Muscle>,
    ): String? {
        require(name.isNotBlank()) { "Name must not be blank" }
        require(primaryMuscle !in secondaryMuscles) { "Primary muscle must not be a secondary one" }
        val exercise = Exercise(idGenerator.newId(), 0, name, type, primaryMuscle, secondaryMuscles)
        return withContext(ioDispatcher) {
            try {
                dao.insertAtEnd(exercise)
                exercise.id
            } catch (_: SQLiteConstraintException) {
                null
            }
        }
    }

    override suspend fun updateExercise(exercise: Exercise): Boolean {
        require(exercise.name == null || exercise.name.isNotBlank()) { "Name must not be blank" }
        require(exercise.primaryMuscle !in exercise.secondaryMuscles) {
            "Primary muscle must not be a secondary one"
        }
        return withContext(ioDispatcher) {
            try {
                dao.update(exercise)
                true
            } catch (_: SQLiteConstraintException) {
                false
            }
        }
    }

    override suspend fun deleteExercise(id: String) = withContext(ioDispatcher) {
        dao.deleteById(id)
    }
}

class RoomWorkoutRepository @Inject constructor(
    private val dao: WorkoutSetDao,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : WorkoutRepository {
    override fun observeSets(): Flow<List<WorkoutSet>> = dao.observeAll()

    override suspend fun addSet(exerciseId: String, value: SetValue) =
        withContext(ioDispatcher) {
            dao.insert(WorkoutSet.of(idGenerator.newId(), exerciseId, value, clock.millis()))
        }

    override suspend fun deleteSet(id: String) = withContext(ioDispatcher) {
        dao.deleteById(id)
    }
}
