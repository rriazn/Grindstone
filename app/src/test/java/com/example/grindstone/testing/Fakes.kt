package com.example.grindstone.testing

import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.data.Routine
import com.example.grindstone.data.RoutineExercise
import com.example.grindstone.data.RoutineItem
import com.example.grindstone.data.RoutineRepository
import com.example.grindstone.data.RoutineWithExercises
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SessionExercise
import com.example.grindstone.data.SessionRepository
import com.example.grindstone.data.SessionWithExercises
import com.example.grindstone.data.SetTarget
import com.example.grindstone.data.SetValue
import com.example.grindstone.data.WorkoutRepository
import com.example.grindstone.data.WorkoutSession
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

fun item(exerciseId: String, sets: Int = 3, minReps: Int? = null, maxReps: Int? = minReps, durationSeconds: Int? = null) =
    RoutineItem(exerciseId, SetTarget(sets, minReps, maxReps, durationSeconds))

/** In-memory [RoutineRepository] with the same contract as the Room implementation */
class FakeRoutineRepository(routines: List<RoutineWithExercises> = emptyList()) : RoutineRepository {
    val routines = MutableStateFlow(routines)

    /** When set, creating and updating wait for it, so tests can interleave other writes */
    var writeGate: CompletableDeferred<Unit>? = null
    private var nextId = 0

    override fun observeRoutines(): Flow<List<RoutineWithExercises>> = routines

    override suspend fun createRoutine(name: String, items: List<RoutineItem>): String? {
        require(name.isNotBlank())
        require(items.isNotEmpty() && items.all { it.target.isValid })
        writeGate?.await()
        if (isTaken(name, exceptId = null)) return null
        val id = "routine-${++nextId}"
        val position = (routines.value.maxOfOrNull { it.routine.position } ?: -1) + 1
        routines.update { it + RoutineWithExercises(Routine(id, position, name), rows(id, items)) }
        return id
    }

    override suspend fun updateRoutine(id: String, name: String, items: List<RoutineItem>): Boolean {
        require(name.isNotBlank())
        require(items.isNotEmpty() && items.all { it.target.isValid })
        writeGate?.await()
        if (isTaken(name, exceptId = id)) return false
        routines.update { all ->
            all.map { if (it.routine.id == id) RoutineWithExercises(it.routine.copy(name = name), rows(id, items)) else it }
        }
        return true
    }

    override suspend fun deleteRoutine(id: String) {
        routines.update { all -> all.filterNot { it.routine.id == id } }
    }

    private fun rows(routineId: String, items: List<RoutineItem>) =
        items.mapIndexed { position, item -> RoutineExercise(routineId, item.exerciseId, position, item.target) }

    private fun isTaken(name: String, exceptId: String?) =
        routines.value.any { it.routine.id != exceptId && it.routine.name.equals(name, ignoreCase = true) }
}

/** In-memory [SessionRepository]; time comes from [workouts], so sets and starts share one clock */
class FakeSessionRepository(
    private val routines: FakeRoutineRepository,
    private val workouts: FakeWorkoutRepository,
) : SessionRepository {
    val sessions = MutableStateFlow<List<SessionWithExercises>>(emptyList())
    private var nextId = 0

    override fun observeSessions(): Flow<List<WorkoutSession>> = sessions.map { all ->
        all.map { it.session }.sortedWith(compareByDescending<WorkoutSession> { it.startedAt }.thenByDescending { it.id })
    }

    override fun observeActiveSession(): Flow<SessionWithExercises?> =
        sessions.map { all -> all.find { it.session.finishedAt == null } }

    override suspend fun startSession(routineId: String): Boolean {
        val routine = routines.routines.value.find { it.routine.id == routineId } ?: return false
        endActive()
        val id = "session-${++nextId}"
        val items = routine.items.map { SessionExercise(id, it.exerciseId, it.position, it.target) }
        val session = WorkoutSession(id, routineId, routine.routine.name, workouts.nowMillis, null)
        sessions.update { it + SessionWithExercises(session, items) }
        return true
    }

    override suspend fun updateActivePlan(items: List<RoutineItem>) {
        require(items.isNotEmpty() && items.all { it.target.isValid })
        sessions.update { all ->
            all.map { entry ->
                if (entry.session.finishedAt != null) {
                    entry
                } else {
                    val id = entry.session.id
                    entry.copy(items = items.mapIndexed { position, item -> SessionExercise(id, item.exerciseId, position, item.target) })
                }
            }
        }
    }

    override suspend fun finishActiveSession() = endActive()

    private fun endActive() {
        val active = sessions.value.find { it.session.finishedAt == null } ?: return
        val hasSets = workouts.sets.value.any { it.createdAt >= active.session.startedAt }
        sessions.update { all ->
            if (hasSets) {
                all.map { if (it === active) it.copy(session = it.session.copy(finishedAt = workouts.nowMillis)) else it }
            } else {
                all.filterNot { it === active }
            }
        }
    }
}
