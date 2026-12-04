package com.example.grindstone.ui.workout

import com.example.grindstone.data.SetTarget
import com.example.grindstone.testing.exercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanProgressTest {
    /** Plan in the given order, each pair is (exercise id, sets done) of a 2 set target */
    private fun plan(vararg items: Pair<String, Int>) =
        items.map { (id, done) -> PlanItem(exercise(id), SetTarget(2), done) }

    @Test
    fun anItemIsDoneOnceItsSetsAreReached() {
        assertFalse(PlanItem(exercise("dip"), SetTarget(3), 2).isDone)
        assertTrue(PlanItem(exercise("dip"), SetTarget(3), 3).isDone)
        assertTrue(PlanItem(exercise("dip"), SetTarget(3), 4).isDone)
    }

    @Test
    fun staysPutWhileTheExerciseHasSetsLeft() {
        val plan = plan("dip" to 1, "squat" to 0)

        assertNull(nextPlanExercise(plan, "dip"))
    }

    @Test
    fun movesToTheNextExerciseOnceAllSetsAreDone() {
        val plan = plan("dip" to 2, "squat" to 0, "deadlift" to 0)

        assertEquals("squat", nextPlanExercise(plan, "dip"))
    }

    @Test
    fun skipsFinishedExercisesGoingForwards() {
        val plan = plan("dip" to 2, "squat" to 2, "deadlift" to 1, "pull_up" to 0)

        assertEquals("deadlift", nextPlanExercise(plan, "dip"))
    }

    @Test
    fun prefersForwardsOverBackwards() {
        val plan = plan("dip" to 0, "squat" to 2, "deadlift" to 0)

        assertEquals("deadlift", nextPlanExercise(plan, "squat"))
    }

    @Test
    fun fromTheMiddleGoesBackWhenNothingIsOpenAhead() {
        val plan = plan("dip" to 0, "squat" to 2, "deadlift" to 2)

        assertEquals("dip", nextPlanExercise(plan, "squat"))
    }

    @Test
    fun fromTheLastExerciseGoesBackToTheFirstOpenOne() {
        val plan = plan("dip" to 2, "squat" to 1, "deadlift" to 0, "pull_up" to 2)

        assertEquals("squat", nextPlanExercise(plan, "pull_up"))
    }

    @Test
    fun fromTheLastExerciseStaysPutWhenNothingIsOpen() {
        val plan = plan("dip" to 2, "squat" to 2)

        assertNull(nextPlanExercise(plan, "squat"))
    }

    @Test
    fun aSingleExerciseStaysPut() {
        assertNull(nextPlanExercise(plan("dip" to 2), "dip"))
    }

    @Test
    fun loggingAnExerciseOutsideThePlanChangesNothing() {
        val plan = plan("dip" to 2, "squat" to 0)

        assertNull(nextPlanExercise(plan, "deadlift"))
    }

    @Test
    fun anEmptyPlanChangesNothing() {
        assertNull(nextPlanExercise(emptyList(), "dip"))
    }
}
