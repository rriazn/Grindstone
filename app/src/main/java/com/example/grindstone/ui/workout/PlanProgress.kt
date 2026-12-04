package com.example.grindstone.ui.workout

import com.example.grindstone.data.Exercise
import com.example.grindstone.data.SetTarget

/** One row of the running workout's plan; [setsDone] counts sets logged since the workout started */
data class PlanItem(val exercise: Exercise, val target: SetTarget, val setsDone: Int) {
    val isDone: Boolean get() = setsDone >= target.sets
}

/** Id to select after a set of [justLoggedId], null keeps the selection; [plan] is in order and counts that set */
fun nextPlanExercise(plan: List<PlanItem>, justLoggedId: String): String? {
    val index = plan.indexOfFirst { it.exercise.id == justLoggedId }
    // Only finishing the last set of an exercise moves on
    if (index < 0 || !plan[index].isDone) return null
    plan.drop(index + 1).firstOrNull { !it.isDone }?.let { return it.exercise.id }
    // Nothing open ahead: go back to the first open one, if any
    return plan.take(index).firstOrNull { !it.isDone }?.exercise?.id
}
