package com.example.grindstone.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
