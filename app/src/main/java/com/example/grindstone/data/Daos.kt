package com.example.grindstone.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY position")
    fun observeAll(): Flow<List<Exercise>>

    @Insert
    suspend fun insert(exercise: Exercise)

    @Update
    suspend fun update(exercise: Exercise)

    /** Cascades to the exercise's sets */
    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM exercises")
    suspend fun nextPosition(): Int

    /** Inserts after the last exercise, reading the position in the same transaction */
    @Transaction
    suspend fun insertAtEnd(exercise: Exercise) = insert(exercise.copy(position = nextPosition()))
}

@Dao
interface WorkoutSetDao {
    /** Newest first; id breaks ties */
    @Query("SELECT * FROM workout_sets ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<WorkoutSet>>

    @Insert
    suspend fun insert(set: WorkoutSet)

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RoutineDao {
    @Transaction
    @Query("SELECT * FROM routines ORDER BY position")
    fun observeAll(): Flow<List<RoutineWithExercises>>

    @Insert
    suspend fun insert(routine: Routine)

    @Insert
    suspend fun insertItems(items: List<RoutineExercise>)

    @Query("UPDATE routines SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteItems(routineId: String)

    /** Cascades to the routine's items, workouts started from it keep their copy */
    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routines")
    suspend fun nextPosition(): Int

    /** Inserts after the last routine, reading the position in the same transaction */
    @Transaction
    suspend fun insertAtEnd(routine: Routine, items: List<RoutineExercise>) {
        insert(routine.copy(position = nextPosition()))
        insertItems(items)
    }

    /** Renames and swaps the whole plan; a taken name throws and rolls everything back */
    @Transaction
    suspend fun replace(id: String, name: String, items: List<RoutineExercise>) {
        rename(id, name)
        deleteItems(id)
        insertItems(items)
    }
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<WorkoutSession>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NULL LIMIT 1")
    fun observeActive(): Flow<SessionWithExercises?>

    @Query("SELECT * FROM workout_sessions WHERE finishedAt IS NULL LIMIT 1")
    suspend fun getActive(): WorkoutSession?

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun getRoutine(id: String): Routine?

    @Query("SELECT * FROM routine_exercises WHERE routineId = :routineId ORDER BY position")
    suspend fun getRoutineItems(routineId: String): List<RoutineExercise>

    @Insert
    suspend fun insert(session: WorkoutSession)

    @Insert
    suspend fun insertItems(items: List<SessionExercise>)

    @Query("DELETE FROM session_exercises WHERE sessionId = :sessionId")
    suspend fun deleteItems(sessionId: String)

    @Query("UPDATE workout_sessions SET finishedAt = :finishedAt WHERE id = :id")
    suspend fun markFinished(id: String, finishedAt: Long)

    /** Cascades to the workout's items */
    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM workout_sets WHERE createdAt >= :since")
    suspend fun countSetsSince(since: Long): Int

    /** Ends [session] at [now], or removes it when nothing was logged so no empty marker stays */
    @Transaction
    suspend fun end(session: WorkoutSession, now: Long) {
        if (countSetsSince(session.startedAt) == 0) deleteById(session.id) else markFinished(session.id, now)
    }

    /** Ends the active workout, if any, and starts one from the routine; false if it is gone */
    @Transaction
    suspend fun start(routineId: String, sessionId: String, now: Long): Boolean {
        val routine = getRoutine(routineId) ?: return false
        val items = getRoutineItems(routineId)
        getActive()?.let { end(it, now) }
        insert(WorkoutSession(sessionId, routine.id, routine.name, now, null))
        insertItems(items.map { SessionExercise(sessionId, it.exerciseId, it.position, it.target) })
        return true
    }

    @Transaction
    suspend fun endActive(now: Long) {
        getActive()?.let { end(it, now) }
    }

    /** Swaps the active workout's plan; false if there is no active workout */
    @Transaction
    suspend fun replaceActiveItems(items: List<RoutineItem>): Boolean {
        val active = getActive() ?: return false
        deleteItems(active.id)
        insertItems(items.mapIndexed { position, item -> SessionExercise(active.id, item.exerciseId, position, item.target) })
        return true
    }
}
