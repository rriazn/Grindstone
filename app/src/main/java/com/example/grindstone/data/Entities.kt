package com.example.grindstone.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Persisted by name, never rename a constant */
enum class ExerciseType { WEIGHT_REPS, REPS, CARDIO, STRETCHING }

/** Persisted by name, never rename a constant */
enum class Muscle {
    CHEST, SHOULDERS, BICEPS, TRICEPS, FOREARMS, UPPER_BACK, LATS, LOWER_BACK,
    ABS, OBLIQUES, GLUTES, QUADS, HAMSTRINGS, ADDUCTORS, CALVES,
}

/** Seeded or user-created exercise; seeded ids are stable keys like "bench_press" */
@Entity(tableName = "exercises", indices = [Index(value = ["name"], unique = true)])
data class Exercise(
    @PrimaryKey val id: String,
    val position: Int,
    /** Null = translated seeded name, else the user's text */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String?,
    val type: ExerciseType,
    val primaryMuscle: Muscle,
    val secondaryMuscles: Set<Muscle>,
)

/** One logged set; [createdAt] is epoch millis UTC, the value columns follow [SetValue] */
@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId"), Index("createdAt")],
)
data class WorkoutSet(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val reps: Int?,
    val weightKg: Double?,
    val durationSeconds: Int?,
    val createdAt: Long,
) {
    companion object
}

/** A plan's target for one exercise; reps are both bounds or neither (exact: min == max), duration is for timed ones */
data class SetTarget(
    val sets: Int,
    val minReps: Int? = null,
    val maxReps: Int? = null,
    val durationSeconds: Int? = null,
) {
    val isValid: Boolean
        get() = sets >= 1 &&
            (minReps == null) == (maxReps == null) &&
            (minReps == null || maxReps == null || minReps <= maxReps) &&
            (durationSeconds == null || durationSeconds > 0)
}

/** One entry of a plan as handed to the repositories; the list order is the plan order */
data class RoutineItem(val exerciseId: String, val target: SetTarget)

/** A saved routine, a template that workouts are started from */
@Entity(tableName = "routines", indices = [Index(value = ["name"], unique = true)])
data class Routine(
    @PrimaryKey val id: String,
    val position: Int,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

@Entity(
    tableName = "routine_exercises",
    primaryKeys = ["routineId", "exerciseId"],
    foreignKeys = [
        ForeignKey(
            entity = Routine::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId")],
)
data class RoutineExercise(
    val routineId: String,
    val exerciseId: String,
    val position: Int,
    @Embedded val target: SetTarget,
)

/** A workout started from a routine, active while finishedAt is null; the name is a snapshot, the id clears on delete */
@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = Routine::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("routineId"), Index("startedAt")],
)
data class WorkoutSession(
    @PrimaryKey val id: String,
    val routineId: String?,
    val routineName: String,
    /** Epoch millis UTC */
    val startedAt: Long,
    val finishedAt: Long?,
)

/** The workout's own copy of the routine's plan, so editing a workout never edits the routine */
@Entity(
    tableName = "session_exercises",
    primaryKeys = ["sessionId", "exerciseId"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exerciseId")],
)
data class SessionExercise(
    val sessionId: String,
    val exerciseId: String,
    val position: Int,
    @Embedded val target: SetTarget,
)

/** [items] are in plan order, the repositories sort them because Room does not */
data class RoutineWithExercises(
    @Embedded val routine: Routine,
    @Relation(parentColumn = "id", entityColumn = "routineId") val items: List<RoutineExercise>,
)

/** [items] are in plan order, the repositories sort them because Room does not */
data class SessionWithExercises(
    @Embedded val session: WorkoutSession,
    @Relation(parentColumn = "id", entityColumn = "sessionId") val items: List<SessionExercise>,
)
