package com.example.grindstone.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.example.grindstone.data.SetValue.Duration
import com.example.grindstone.data.ExerciseType.REPS
import com.example.grindstone.data.ExerciseType.STRETCHING
import com.example.grindstone.data.Muscle.ABS
import com.example.grindstone.data.Muscle.FOREARMS
import com.example.grindstone.data.Muscle.OBLIQUES
import com.example.grindstone.data.SetValue.WeightReps
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RepositoriesTest {
    private val db = GrindstoneDatabase.create(
        ApplicationProvider.getApplicationContext<Context>(),
        name = null,
    )
    private val now = Instant.parse("2026-10-07T18:30:00Z")
    private var nextId = 0

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun exerciseRepositoryExposesSeededExercises() = runTest {
        val exercises = exerciseRepository(StandardTestDispatcher(testScheduler)).observeExercises().first()

        assertEquals(SEEDED_EXERCISE_IDS, exercises.map { it.id })
    }

    @Test
    fun createExerciseAppendsWithGeneratedId() = runTest {
        val repository = exerciseRepository(StandardTestDispatcher(testScheduler))

        val id = repository.createExercise("Plank", STRETCHING, ABS, setOf(OBLIQUES))

        assertEquals("id-1", id)
        assertEquals(
            Exercise("id-1", 10, "Plank", STRETCHING, ABS, setOf(OBLIQUES)),
            repository.observeExercises().first().last(),
        )
    }

    @Test
    fun createExerciseWithTakenNameReturnsNullAndInsertsNothing() = runTest {
        val repository = exerciseRepository(StandardTestDispatcher(testScheduler))
        repository.createExercise("Plank", STRETCHING, ABS, emptySet())

        val id = repository.createExercise("PLANK", STRETCHING, ABS, emptySet())

        assertNull(id)
        assertEquals(11, repository.observeExercises().first().size)
    }

    @Test
    fun createExerciseRejectsPrimaryAmongSecondaries() {
        val repository = exerciseRepository(StandardTestDispatcher())

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.createExercise("X", REPS, ABS, setOf(ABS)) }
        }
    }

    @Test
    fun updateExerciseChangesFieldsAndKeepsPosition() = runTest {
        val repository = exerciseRepository(StandardTestDispatcher(testScheduler))
        val benchPress = repository.observeExercises().first().first { it.id == "bench_press" }
        val edited = benchPress.copy(name = "Flat Bench", secondaryMuscles = benchPress.secondaryMuscles + FOREARMS)

        assertTrue(repository.updateExercise(edited))

        assertEquals(edited, repository.observeExercises().first().first { it.id == "bench_press" })
        assertEquals(0, edited.position)
    }

    @Test
    fun updateExerciseMayChangeCaseOfItsOwnName() = runTest {
        val repository = exerciseRepository(StandardTestDispatcher(testScheduler))
        val id = repository.createExercise("plank", STRETCHING, ABS, emptySet())!!
        val plank = repository.observeExercises().first().first { it.id == id }

        assertTrue(repository.updateExercise(plank.copy(name = "Plank")))
    }

    @Test
    fun updateExerciseToAnotherExercisesNameReturnsFalseAndChangesNothing() = runTest {
        val repository = exerciseRepository(StandardTestDispatcher(testScheduler))
        repository.createExercise("Plank", STRETCHING, ABS, emptySet())
        val squat = repository.observeExercises().first().first { it.id == "squat" }

        assertEquals(false, repository.updateExercise(squat.copy(name = "plank")))

        assertEquals(squat, repository.observeExercises().first().first { it.id == "squat" })
    }

    @Test
    fun deleteExerciseRemovesItAndItsSets() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val exercises = exerciseRepository(dispatcher)
        val workouts = workoutRepository(dispatcher)
        workouts.addSet("squat", WeightReps(5, 100.0))
        workouts.addSet("dip", WeightReps(8, 0.0))

        exercises.deleteExercise("squat")

        assertTrue("squat" !in exercises.observeExercises().first().map { it.id })
        assertEquals(listOf("dip"), workouts.observeSets().first().map { it.exerciseId })
    }

    @Test
    fun addSetStoresGeneratedIdAndCurrentTimeInUtcMillis() = runTest {
        val repository = workoutRepository(StandardTestDispatcher(testScheduler))

        repository.addSet("deadlift", WeightReps(3, 140.5))

        assertEquals(
            listOf(WorkoutSet.of("id-1", "deadlift", WeightReps(3, 140.5), now.toEpochMilli())),
            repository.observeSets().first(),
        )
    }

    @Test
    fun addSetStoresDurationOnly() = runTest {
        val repository = workoutRepository(StandardTestDispatcher(testScheduler))

        repository.addSet("squat", Duration(600))

        assertEquals(
            listOf(WorkoutSet("id-1", "squat", null, null, 600, now.toEpochMilli())),
            repository.observeSets().first(),
        )
    }

    @Test
    fun observeSetsEmitsOnAddAndDelete() = runTest {
        val repository = workoutRepository(StandardTestDispatcher(testScheduler))

        repository.observeSets().test {
            assertEquals(emptyList<WorkoutSet>(), awaitItem())

            repository.addSet("squat", WeightReps(5, 100.0))
            assertEquals(listOf("id-1"), awaitItem().map { it.id })

            repository.deleteSet("id-1")
            assertEquals(emptyList<WorkoutSet>(), awaitItem())
        }
    }

    private fun exerciseRepository(dispatcher: TestDispatcher) = RoomExerciseRepository(
        dao = db.exerciseDao(),
        idGenerator = { "id-${++nextId}" },
        ioDispatcher = dispatcher,
    )

    private fun workoutRepository(dispatcher: TestDispatcher) = RoomWorkoutRepository(
        dao = db.workoutSetDao(),
        clock = Clock.fixed(now, ZoneOffset.UTC),
        idGenerator = { "id-${++nextId}" },
        ioDispatcher = dispatcher,
    )
}
