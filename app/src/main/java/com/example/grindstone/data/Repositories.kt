package com.example.grindstone.data

import com.example.grindstone.di.IoDispatcher
import android.database.sqlite.SQLiteConstraintException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

interface RoutineRepository {
    /** Routines in creation order, each with its items in plan order */
    fun observeRoutines(): Flow<List<RoutineWithExercises>>

    /** Appends a routine; returns its id, or null if the name is taken (ignoring case) */
    suspend fun createRoutine(name: String, items: List<RoutineItem>): String?

    /** Renames the routine and replaces its plan; false if another routine has the name */
    suspend fun updateRoutine(id: String, name: String, items: List<RoutineItem>): Boolean

    /** Deletes the routine; workouts started from it and their log markers stay */
    suspend fun deleteRoutine(id: String)
}

interface SessionRepository {
    /** All workouts, newest first */
    fun observeSessions(): Flow<List<WorkoutSession>>

    /** The running workout with its plan in order, null when none runs */
    fun observeActiveSession(): Flow<SessionWithExercises?>

    /** Ends the running workout and starts one from the routine; false if the routine is gone */
    suspend fun startSession(routineId: String): Boolean

    /** Replaces the running workout's plan only, the routine it came from is untouched */
    suspend fun updateActivePlan(items: List<RoutineItem>)

    /** Ends the running workout, or removes it if no set was logged since it started */
    suspend fun finishActiveSession()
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

private fun requireValidPlan(items: List<RoutineItem>) {
    require(items.isNotEmpty()) { "A plan needs an exercise" }
    require(items.map { it.exerciseId }.toSet().size == items.size) { "An exercise may appear once" }
    require(items.all { it.target.isValid }) { "Invalid target" }
}

class RoomRoutineRepository @Inject constructor(
    private val dao: RoutineDao,
    private val idGenerator: IdGenerator,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : RoutineRepository {
    override fun observeRoutines(): Flow<List<RoutineWithExercises>> = dao.observeAll().map { routines ->
        routines.map { it.copy(items = it.items.sortedBy { item -> item.position }) }
    }

    override suspend fun createRoutine(name: String, items: List<RoutineItem>): String? {
        require(name.isNotBlank()) { "Name must not be blank" }
        requireValidPlan(items)
        val routine = Routine(idGenerator.newId(), 0, name)
        val rows = items.mapIndexed { position, item -> RoutineExercise(routine.id, item.exerciseId, position, item.target) }
        return withContext(ioDispatcher) {
            try {
                dao.insertAtEnd(routine, rows)
                routine.id
            } catch (_: SQLiteConstraintException) {
                null
            }
        }
    }

    override suspend fun updateRoutine(id: String, name: String, items: List<RoutineItem>): Boolean {
        require(name.isNotBlank()) { "Name must not be blank" }
        requireValidPlan(items)
        val rows = items.mapIndexed { position, item -> RoutineExercise(id, item.exerciseId, position, item.target) }
        return withContext(ioDispatcher) {
            try {
                dao.replace(id, name, rows)
                true
            } catch (_: SQLiteConstraintException) {
                false
            }
        }
    }

    override suspend fun deleteRoutine(id: String) = withContext(ioDispatcher) {
        dao.deleteById(id)
    }
}

class RoomSessionRepository @Inject constructor(
    private val dao: SessionDao,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SessionRepository {
    override fun observeSessions(): Flow<List<WorkoutSession>> = dao.observeAll()

    override fun observeActiveSession(): Flow<SessionWithExercises?> = dao.observeActive().map { active ->
        active?.copy(items = active.items.sortedBy { it.position })
    }

    override suspend fun startSession(routineId: String): Boolean = withContext(ioDispatcher) {
        dao.start(routineId, idGenerator.newId(), clock.millis())
    }

    override suspend fun updateActivePlan(items: List<RoutineItem>) {
        requireValidPlan(items)
        withContext(ioDispatcher) { dao.replaceActiveItems(items) }
    }

    override suspend fun finishActiveSession() = withContext(ioDispatcher) {
        dao.endActive(clock.millis())
    }
}
