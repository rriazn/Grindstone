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
import com.example.grindstone.testing.item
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

    @Test
    fun createRoutineStoresItemsInOrderWithTargets() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))

        val id = repository.createRoutine(
            "Push day",
            listOf(item("dip", sets = 2), item("bench_press", sets = 3, minReps = 8, maxReps = 12)),
        )

        assertEquals("id-1", id)
        val routine = repository.observeRoutines().first().single()
        assertEquals(Routine("id-1", 0, "Push day"), routine.routine)
        assertEquals(
            listOf(
                RoutineExercise("id-1", "dip", 0, SetTarget(2)),
                RoutineExercise("id-1", "bench_press", 1, SetTarget(3, 8, 12)),
            ),
            routine.items,
        )
    }

    @Test
    fun createRoutineAppendsAfterTheLastOne() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        repository.createRoutine("A", listOf(item("dip")))

        repository.createRoutine("B", listOf(item("dip")))

        assertEquals(listOf("A", "B"), repository.observeRoutines().first().map { it.routine.name })
        assertEquals(listOf(0, 1), repository.observeRoutines().first().map { it.routine.position })
    }

    @Test
    fun createRoutineWithTakenNameReturnsNullAndInsertsNothing() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        repository.createRoutine("Push day", listOf(item("dip")))

        val id = repository.createRoutine("PUSH DAY", listOf(item("squat")))

        assertNull(id)
        assertEquals(1, repository.observeRoutines().first().size)
    }

    @Test
    fun createRoutineRejectsEmptyOrRepeatedOrInvalidPlans() {
        val repository = routineRepository(StandardTestDispatcher())

        listOf(
            emptyList(),
            listOf(item("dip"), item("dip")),
            listOf(item("dip", sets = 0)),
            listOf(item("dip", minReps = 12, maxReps = 8)),
        ).forEach { items ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.createRoutine("X", items) }
            }
        }
    }

    @Test
    fun updateRoutineRenamesAndReplacesItsPlan() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        val id = repository.createRoutine("Push", listOf(item("dip"), item("squat")))!!

        assertTrue(repository.updateRoutine(id, "Pull", listOf(item("pull_up", sets = 4), item("dip"))))

        val routine = repository.observeRoutines().first().single()
        assertEquals("Pull", routine.routine.name)
        assertEquals(listOf("pull_up", "dip"), routine.items.map { it.exerciseId })
        assertEquals(4, routine.items.first().target.sets)
    }

    @Test
    fun updateRoutineToAnotherRoutinesNameReturnsFalseAndChangesNothing() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        repository.createRoutine("Push", listOf(item("dip")))
        val id = repository.createRoutine("Pull", listOf(item("pull_up")))!!

        assertEquals(false, repository.updateRoutine(id, "push", listOf(item("squat"))))

        val pull = repository.observeRoutines().first().single { it.routine.id == id }
        assertEquals("Pull", pull.routine.name)
        assertEquals(listOf("pull_up"), pull.items.map { it.exerciseId })
    }

    @Test
    fun updateRoutineMayChangeCaseOfItsOwnName() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        val id = repository.createRoutine("push", listOf(item("dip")))!!

        assertTrue(repository.updateRoutine(id, "Push", listOf(item("dip"))))
    }

    @Test
    fun deleteRoutineRemovesItAndItsItems() = runTest {
        val repository = routineRepository(StandardTestDispatcher(testScheduler))
        val id = repository.createRoutine("Push", listOf(item("dip")))!!

        repository.deleteRoutine(id)

        assertEquals(emptyList<RoutineWithExercises>(), repository.observeRoutines().first())
        assertEquals(0, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM routine_exercises").use { it.moveToFirst(); it.getInt(0) })
    }

    @Test
    fun deletingAnExerciseRemovesItFromRoutinesAndWorkouts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val id = routines.createRoutine("Legs", listOf(item("squat"), item("leg_press")))!!
        sessions.startSession(id)

        exerciseRepository(dispatcher).deleteExercise("squat")

        assertEquals(listOf("leg_press"), routines.observeRoutines().first().single().items.map { it.exerciseId })
        assertEquals(listOf("leg_press"), sessions.observeActiveSession().first()!!.items.map { it.exerciseId })
    }

    @Test
    fun startSessionCopiesTheRoutineAndSnapshotsItsName() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val routineId = routines.createRoutine("Push", listOf(item("dip", 2), item("bench_press", 3, 8, 12)))!!

        assertTrue(sessions.startSession(routineId))

        val active = sessions.observeActiveSession().first()!!
        assertEquals(WorkoutSession("id-2", routineId, "Push", now.toEpochMilli(), null), active.session)
        assertEquals(
            listOf(
                SessionExercise("id-2", "dip", 0, SetTarget(2)),
                SessionExercise("id-2", "bench_press", 1, SetTarget(3, 8, 12)),
            ),
            active.items,
        )
    }

    @Test
    fun startSessionWithUnknownRoutineReturnsFalse() = runTest {
        val sessions = sessionRepository(StandardTestDispatcher(testScheduler))

        assertEquals(false, sessions.startSession("missing"))

        assertNull(sessions.observeActiveSession().first())
    }

    @Test
    fun editingTheActivePlanLeavesTheRoutineUntouched() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val routineId = routines.createRoutine("Push", listOf(item("dip", 2), item("bench_press", 3)))!!
        sessions.startSession(routineId)

        sessions.updateActivePlan(listOf(item("bench_press", 5), item("squat", 1)))

        assertEquals(
            listOf("bench_press" to 5, "squat" to 1),
            sessions.observeActiveSession().first()!!.items.map { it.exerciseId to it.target.sets },
        )
        assertEquals(
            listOf("dip" to 2, "bench_press" to 3),
            routines.observeRoutines().first().single().items.map { it.exerciseId to it.target.sets },
        )
    }

    @Test
    fun deletingTheRoutineKeepsTheWorkoutAndItsMarker() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val routineId = routines.createRoutine("Push", listOf(item("dip")))!!
        sessions.startSession(routineId)

        routines.deleteRoutine(routineId)

        val session = sessions.observeSessions().first().single()
        assertNull(session.routineId)
        assertEquals("Push", session.routineName)
        assertEquals(listOf("dip"), sessions.observeActiveSession().first()!!.items.map { it.exerciseId })
    }

    @Test
    fun finishingAWorkoutWithoutSetsRemovesIt() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        sessions.startSession(routines.createRoutine("Push", listOf(item("dip")))!!)

        sessions.finishActiveSession()

        assertEquals(emptyList<WorkoutSession>(), sessions.observeSessions().first())
        assertNull(sessions.observeActiveSession().first())
    }

    @Test
    fun finishingAWorkoutWithSetsKeepsItFinished() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        sessions.startSession(routines.createRoutine("Push", listOf(item("dip")))!!)
        workoutRepository(dispatcher).addSet("dip", WeightReps(8, 0.0))

        sessions.finishActiveSession()

        assertEquals(now.toEpochMilli(), sessions.observeSessions().first().single().finishedAt)
        assertNull(sessions.observeActiveSession().first())
    }

    @Test
    fun startingAnotherWorkoutEndsTheRunningOne() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val push = routines.createRoutine("Push", listOf(item("dip")))!!
        val pull = routines.createRoutine("Pull", listOf(item("pull_up")))!!
        sessions.startSession(push)
        workoutRepository(dispatcher).addSet("dip", WeightReps(8, 0.0))

        sessions.startSession(pull)

        assertEquals("Pull", sessions.observeActiveSession().first()!!.session.routineName)
        assertEquals(
            listOf("Pull" to null, "Push" to now.toEpochMilli()),
            sessions.observeSessions().first().map { it.routineName to it.finishedAt },
        )
    }

    @Test
    fun startingAnotherWorkoutDropsTheRunningOneIfNothingWasLogged() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val routines = routineRepository(dispatcher)
        val sessions = sessionRepository(dispatcher)
        val push = routines.createRoutine("Push", listOf(item("dip")))!!
        val pull = routines.createRoutine("Pull", listOf(item("pull_up")))!!
        sessions.startSession(push)

        sessions.startSession(pull)

        assertEquals(listOf("Pull"), sessions.observeSessions().first().map { it.routineName })
    }

    private fun routineRepository(dispatcher: TestDispatcher) = RoomRoutineRepository(
        dao = db.routineDao(),
        idGenerator = { "id-${++nextId}" },
        ioDispatcher = dispatcher,
    )

    private fun sessionRepository(dispatcher: TestDispatcher) = RoomSessionRepository(
        dao = db.sessionDao(),
        clock = Clock.fixed(now, ZoneOffset.UTC),
        idGenerator = { "id-${++nextId}" },
        ioDispatcher = dispatcher,
    )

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
