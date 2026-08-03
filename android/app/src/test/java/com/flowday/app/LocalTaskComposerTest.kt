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
}
