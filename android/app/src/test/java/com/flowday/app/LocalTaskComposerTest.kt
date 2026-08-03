package com.flowday.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTaskComposerTest {
    @Test fun errandsBecomeARoutePipeline() {
        val task = LocalTaskComposer.compose("Pick up groceries", Area.PERSONAL, Horizon.DAY)
        assertEquals(TaskKind.ERRAND, task.kind)
        assertEquals("Errand loop", task.lane)
        assertTrue(task.steps.size >= 3)
    }

    @Test fun voiceInputCanCreateParallelTasks() {
        val tasks = LocalTaskComposer.composeVoice("Get groceries and return a package", Area.PERSONAL, Horizon.DAY)
        assertEquals(2, tasks.size)
        assertTrue(tasks.all { it.kind == TaskKind.ERRAND })
    }

    @Test fun peerMergeKeepsNewerStepEditsAndBothPhonesConverge() {
        val local = task(
            id = "shared",
            updatedAt = 200,
            step = PlanStep(id = "step", title = "Call", minutes = 5, done = false, updatedAt = 100),
        )
        val remote = task(
            id = "shared",
            updatedAt = 150,
            step = PlanStep(id = "step", title = "Call", minutes = 5, done = true, updatedAt = 300),
        )

        val localResult = PeerMerge.merge(listOf(local), listOf(remote))
        val remoteResult = PeerMerge.merge(listOf(remote), listOf(local))

        assertEquals(localResult, remoteResult)
        assertTrue(localResult.single().steps.single().done)
    }

    @Test fun peerMergeUnionsTasksInsteadOfOverwritingAPlan() {
        val work = task("work", 100, PlanStep(id = "w", title = "Draft", minutes = 20))
        val personal = task("personal", 200, PlanStep(id = "p", title = "Pickup", minutes = 10))

        val result = PeerMerge.merge(listOf(work), listOf(personal))

        assertEquals(setOf("work", "personal"), result.map { it.id }.toSet())
    }

    private fun task(id: String, updatedAt: Long, step: PlanStep) = PlanTask(
        id = id,
        title = id,
        area = Area.WORK,
        horizon = Horizon.DAY,
        whenLabel = "Today",
        kind = TaskKind.FOCUS,
        lane = "Test",
        steps = listOf(step),
        updatedAt = updatedAt,
    )
}
