package com.example.grindstone.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private fun seeded(
    position: Int,
    id: String,
    primary: Muscle,
    vararg secondary: Muscle,
) = Exercise(id, position, null, ExerciseType.WEIGHT_REPS, primary, secondary.toSet())

/** Exercises seeded on database creation, in display order */
val SEEDED_EXERCISES: List<Exercise> = listOf(
    seeded(0, "bench_press", Muscle.CHEST, Muscle.SHOULDERS, Muscle.TRICEPS),
    seeded(1, "squat", Muscle.QUADS, Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.LOWER_BACK),
    seeded(2, "deadlift", Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.LOWER_BACK, Muscle.UPPER_BACK, Muscle.FOREARMS),
    seeded(3, "overhead_press", Muscle.SHOULDERS, Muscle.TRICEPS, Muscle.UPPER_BACK),
    seeded(4, "barbell_row", Muscle.UPPER_BACK, Muscle.BICEPS, Muscle.LATS, Muscle.LOWER_BACK),
    seeded(5, "pull_up", Muscle.LATS, Muscle.BICEPS, Muscle.FOREARMS, Muscle.UPPER_BACK),
    seeded(6, "dip", Muscle.TRICEPS, Muscle.CHEST, Muscle.SHOULDERS),
    seeded(7, "bicep_curl", Muscle.BICEPS, Muscle.FOREARMS),
    seeded(8, "lat_pulldown", Muscle.LATS, Muscle.BICEPS, Muscle.UPPER_BACK),
    seeded(9, "leg_press", Muscle.QUADS, Muscle.GLUTES, Muscle.HAMSTRINGS),
)

/** Stable keys of the seeded exercises, in display order */
val SEEDED_EXERCISE_IDS: List<String> = SEEDED_EXERCISES.map { it.id }

/** v1 seeded muscles as literals, frozen so later seed changes can't alter the migration */
private val V1_SEEDED_MUSCLES = listOf(
    Triple("bench_press", "CHEST", "SHOULDERS,TRICEPS"),
    Triple("squat", "QUADS", "LOWER_BACK,GLUTES,HAMSTRINGS"),
    Triple("deadlift", "HAMSTRINGS", "FOREARMS,UPPER_BACK,LOWER_BACK,GLUTES"),
    Triple("overhead_press", "SHOULDERS", "TRICEPS,UPPER_BACK"),
    Triple("barbell_row", "UPPER_BACK", "BICEPS,LATS,LOWER_BACK"),
    Triple("pull_up", "LATS", "BICEPS,FOREARMS,UPPER_BACK"),
    Triple("dip", "TRICEPS", "CHEST,SHOULDERS"),
    Triple("bicep_curl", "BICEPS", "FOREARMS"),
    Triple("lat_pulldown", "LATS", "BICEPS,UPPER_BACK"),
    Triple("leg_press", "QUADS", "GLUTES,HAMSTRINGS"),
)

/** Rebuilds both tables child first, so no drop hits a table that is still referenced */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workout_sets RENAME TO _old_workout_sets")
        db.execSQL("ALTER TABLE exercises RENAME TO _old_exercises")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exercises` (`id` TEXT NOT NULL, `position` INTEGER NOT NULL, " +
                "`name` TEXT COLLATE NOCASE, `type` TEXT NOT NULL, `primaryMuscle` TEXT NOT NULL, " +
                "`secondaryMuscles` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        V1_SEEDED_MUSCLES.forEach { (id, primary, secondary) ->
            db.execSQL(
                "INSERT INTO exercises (id, position, name, type, primaryMuscle, secondaryMuscles) " +
                    "SELECT id, position, NULL, 'WEIGHT_REPS', ?, ? FROM _old_exercises WHERE id = ?",
                arrayOf<Any>(primary, secondary, id),
            )
        }
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_sets` (`id` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
                "`reps` INTEGER, `weightKg` REAL, `durationSeconds` INTEGER, `createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO workout_sets (id, exerciseId, reps, weightKg, durationSeconds, createdAt) " +
                "SELECT id, exerciseId, reps, weightKg, NULL, createdAt FROM _old_workout_sets",
        )
        db.execSQL("DROP TABLE _old_workout_sets")
        db.execSQL("DROP TABLE _old_exercises")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_exercises_name` ON `exercises` (`name`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_createdAt` ON `workout_sets` (`createdAt`)")
    }
}

/** Adds routines and workouts; only new tables, so existing data is untouched */
private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routines` (`id` TEXT NOT NULL, `position` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL COLLATE NOCASE, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_routines_name` ON `routines` (`name`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routine_exercises` (`routineId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, `sets` INTEGER NOT NULL, `minReps` INTEGER, `maxReps` INTEGER, " +
                "`durationSeconds` INTEGER, PRIMARY KEY(`routineId`, `exerciseId`), " +
                "FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_routine_exercises_exerciseId` ON `routine_exercises` (`exerciseId`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` TEXT NOT NULL, `routineId` TEXT, " +
                "`routineName` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_routineId` ON `workout_sessions` (`routineId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_startedAt` ON `workout_sessions` (`startedAt`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `session_exercises` (`sessionId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, `sets` INTEGER NOT NULL, `minReps` INTEGER, `maxReps` INTEGER, " +
                "`durationSeconds` INTEGER, PRIMARY KEY(`sessionId`, `exerciseId`), " +
                "FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_session_exercises_exerciseId` ON `session_exercises` (`exerciseId`)",
        )
    }
}

@Database(
    entities = [
        Exercise::class,
        WorkoutSet::class,
        Routine::class,
        RoutineExercise::class,
        WorkoutSession::class,
        SessionExercise::class,
    ],
    version = GrindstoneDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class GrindstoneDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutSetDao(): WorkoutSetDao
    abstract fun routineDao(): RoutineDao
    abstract fun sessionDao(): SessionDao

    companion object {
        const val VERSION = 3
        const val NAME = "grindstone.db"

        /** Each schema change needs an explicit Migration, never a destructive fallback */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        /** Builds the database; `name = null` is in-memory (tests) */
        fun create(context: Context, name: String? = NAME): GrindstoneDatabase {
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, GrindstoneDatabase::class.java)
            } else {
                Room.databaseBuilder(context, GrindstoneDatabase::class.java, name)
            }
            return builder
                .addMigrations(*MIGRATIONS)
                .addCallback(SeedCallback)
                .build()
        }
    }

    private object SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            val converters = Converters()
            SEEDED_EXERCISES.forEach { exercise ->
                val values = ContentValues().apply {
                    put("id", exercise.id)
                    put("position", exercise.position)
                    putNull("name")
                    put("type", exercise.type.name)
                    put("primaryMuscle", exercise.primaryMuscle.name)
                    put("secondaryMuscles", converters.fromMuscles(exercise.secondaryMuscles))
                }
                db.insert("exercises", SQLiteDatabase.CONFLICT_ABORT, values)
            }
        }
    }
}
