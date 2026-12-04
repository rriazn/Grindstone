package com.example.grindstone.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.grindstone.data.SetValue.WeightReps
import com.example.grindstone.testing.customExercise
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Builds a real v1 file from the exported schema, so Room migrates as in production */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun createVersion1Database(name: String, vararg sets: Array<Any>) {
        context.deleteDatabase(name)
        context.getDatabasePath(name).parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS `exercises` (`id` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `workout_sets` (`id` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
                    "`reps` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_exerciseId` ON `workout_sets` (`exerciseId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sets_createdAt` ON `workout_sets` (`createdAt`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                    "VALUES(42, '80c77f557c3fa5871ab9d921cee97488')",
            )
            SEEDED_EXERCISE_IDS.forEachIndexed { position, id ->
                db.execSQL("INSERT INTO exercises (id, position) VALUES (?, ?)", arrayOf<Any>(id, position))
            }
            sets.forEach { db.execSQL("INSERT INTO workout_sets VALUES (?, ?, ?, ?, ?)", it) }
            db.version = 1
        } finally {
            db.close()
        }
    }

    private fun migrated(name: String, test: suspend (GrindstoneDatabase) -> Unit): TestResult = runTest {
        createVersion1Database(
            name,
            arrayOf("s1", "squat", 5, 100.0, 1000L),
            arrayOf("s2", "pull_up", 8, 0.0, 2000L),
        )
        val db = GrindstoneDatabase.create(context, name)
        try {
            test(db)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratedDatabaseMatchesAFreshOne() = migrated("migration-fresh.db") { db ->
        assertEquals(SEEDED_EXERCISES, db.exerciseDao().observeAll().first())
        assertEquals(
            listOf(
                WorkoutSet.of("s2", "pull_up", WeightReps(8, 0.0), 2000),
                WorkoutSet.of("s1", "squat", WeightReps(5, 100.0), 1000),
            ),
            db.workoutSetDao().observeAll().first(),
        )
    }

    @Test
    fun migratedDatabaseStillEnforcesForeignKeys() = migrated("migration-fk.db") { db ->
        val result = runCatching {
            db.workoutSetDao().insert(WorkoutSet.of("x", "unknown", WeightReps(1, 1.0), 0))
        }

        assertTrue(result.exceptionOrNull() is SQLiteConstraintException)
    }

    @Test
    fun migratedDatabaseCascadesExerciseDeletes() = migrated("migration-cascade.db") { db ->
        db.exerciseDao().deleteById("squat")

        assertEquals(listOf("s2"), db.workoutSetDao().observeAll().first().map { it.id })
    }

    @Test
    fun migratedDatabaseAcceptsCustomExercises() = migrated("migration-custom.db") { db ->
        assertEquals(10, db.exerciseDao().nextPosition())

        val plank = customExercise("p1", ExerciseType.STRETCHING, name = "Plank", position = 10)
        db.exerciseDao().insert(plank)

        assertEquals(plank, db.exerciseDao().observeAll().first().last())
    }

    @Test
    fun migratedDatabaseAcceptsRoutinesAndWorkouts() = migrated("migration-routines.db") { db ->
        db.routineDao().insertAtEnd(
            Routine("r1", 0, "Push"),
            listOf(RoutineExercise("r1", "squat", 0, SetTarget(3, 8, 12))),
        )
        assertTrue(db.sessionDao().start("r1", "w1", 5000L))

        assertEquals(listOf("Push"), db.routineDao().observeAll().first().map { it.routine.name })
        assertEquals(listOf("squat"), db.sessionDao().observeActive().first()!!.items.map { it.exerciseId })
    }

    @Test
    fun migratedDatabaseCascadesExerciseDeletesIntoPlans() = migrated("migration-plans.db") { db ->
        db.routineDao().insertAtEnd(
            Routine("r1", 0, "Push"),
            listOf(RoutineExercise("r1", "squat", 0, SetTarget(3)), RoutineExercise("r1", "dip", 1, SetTarget(3))),
        )
        db.sessionDao().start("r1", "w1", 5000L)

        db.exerciseDao().deleteById("squat")

        assertEquals(listOf("dip"), db.routineDao().observeAll().first().single().items.map { it.exerciseId })
        assertEquals(listOf("dip"), db.sessionDao().observeActive().first()!!.items.map { it.exerciseId })
    }
}
