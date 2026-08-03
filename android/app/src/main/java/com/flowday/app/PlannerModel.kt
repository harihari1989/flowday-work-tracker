package com.flowday.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class Area { WORK, PERSONAL }
enum class Horizon { DAY, WEEK, MONTH, YEAR }
enum class TaskKind { FOCUS, ERRAND, ADMIN, ROUTINE }

data class PlanStep(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val minutes: Int,
    val done: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

data class PlanTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val area: Area,
    val horizon: Horizon,
    val whenLabel: String,
    val kind: TaskKind,
    val lane: String,
    val steps: List<PlanStep>,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val progress: Int get() = if (steps.isEmpty()) 0 else steps.count { it.done } * 100 / steps.size
    val openMinutes: Int get() = steps.filterNot { it.done }.sumOf { it.minutes }
}

/**
 * Small, deterministic on-device planner. It deliberately uses no network or account and
 * produces useful results even on Android devices that do not have an LLM runtime.
 * The TaskComposer boundary can later host a bundled LiteRT model without changing the UI.
 */
object LocalTaskComposer {
    fun compose(title: String, area: Area, horizon: Horizon): PlanTask {
        val lower = title.lowercase()
        val errand = listOf("grocer", "shop", "pick up", "drop off", "errand", "return", "pharmacy").any(lower::contains)
        val admin = listOf("call", "book", "schedule", "appointment", "email", "reply").any(lower::contains)
        val pieces = when {
            errand -> listOf(
                "Confirm the list, hours, and what to bring" to 8,
                "Group the stop with nearby errands" to 5,
                "Complete the stop" to 20,
                "Put items away and close the loop" to 5,
            )
            admin -> listOf(
                "Gather the context and desired outcome" to 8,
                "Make contact or send the request" to 12,
                "Confirm the next step on the calendar" to 5,
            )
            area == Area.WORK -> listOf(
                "Define the finished outcome" to 10,
                "Create the smallest useful first pass" to 25,
                "Review, tighten, and resolve gaps" to 20,
                "Share it and capture the next action" to 10,
            )
            else -> listOf(
                "Decide what done looks like" to 5,
                "Prepare what you need" to 10,
                "Complete one focused pass" to 25,
                "Reset the space and note any follow-up" to 8,
            )
        }
        return PlanTask(
            title = title.trim(),
            area = area,
            horizon = horizon,
            whenLabel = when (horizon) {
                Horizon.DAY -> "Next open block"
                Horizon.WEEK -> "This week"
                Horizon.MONTH -> "This month"
                Horizon.YEAR -> "This year"
            },
            kind = if (errand) TaskKind.ERRAND else if (admin) TaskKind.ADMIN else TaskKind.FOCUS,
            lane = if (errand) "Errand loop" else if (admin) "Quick wins" else if (area == Area.WORK) "Deep work" else "Personal focus",
            steps = pieces.map { (step, minutes) -> PlanStep(title = step, minutes = minutes) },
        )
    }

    fun composeVoice(transcript: String, area: Area, horizon: Horizon): List<PlanTask> =
        transcript.split(Regex("\\s+(?:and then|then|and)\\s+", RegexOption.IGNORE_CASE))
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map { compose(it, area, horizon) }
}

class TaskRepository(context: Context) {
    private val preferences = context.getSharedPreferences("flowday", Context.MODE_PRIVATE)

    fun load(): List<PlanTask> {
        val encoded = preferences.getString("tasks", null) ?: return starterTasks()
        return runCatching { TaskCodec.decode(encoded) }.getOrElse { starterTasks() }
    }

    fun save(tasks: List<PlanTask>) {
        preferences.edit().putString("tasks", TaskCodec.encode(tasks)).apply()
    }
}

object TaskCodec {
    fun encode(tasks: List<PlanTask>): String = JSONArray().apply {
        tasks.forEach { put(it.toJson()) }
    }.toString()

    fun decode(encoded: String): List<PlanTask> {
        val array = JSONArray(encoded)
        return List(array.length()) { index -> array.getJSONObject(index).toTask() }
    }

    private fun PlanTask.toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("area", area.name)
        put("horizon", horizon.name)
        put("when", whenLabel)
        put("kind", kind.name)
        put("lane", lane)
        put("updatedAt", updatedAt)
        put("steps", JSONArray().apply {
            steps.forEach { step -> put(JSONObject().apply {
                put("id", step.id)
                put("title", step.title)
                put("minutes", step.minutes)
                put("done", step.done)
                put("updatedAt", step.updatedAt)
            }) }
        })
    }

    private fun JSONObject.toTask(): PlanTask {
        val stepArray = getJSONArray("steps")
        return PlanTask(
            id = getString("id"),
            title = getString("title"),
            area = Area.valueOf(getString("area")),
            horizon = Horizon.valueOf(getString("horizon")),
            whenLabel = getString("when"),
            kind = TaskKind.valueOf(getString("kind")),
            lane = getString("lane"),
            steps = List(stepArray.length()) { index ->
                stepArray.getJSONObject(index).run {
                    PlanStep(
                        id = getString("id"),
                        title = getString("title"),
                        minutes = getInt("minutes"),
                        done = getBoolean("done"),
                        updatedAt = optLong("updatedAt", 0L),
                    )
                }
            },
            updatedAt = optLong("updatedAt", 0L),
        )
    }
}

/** Deterministic union used by both peers, so neither phone overwrites the other's plan. */
object PeerMerge {
    fun merge(local: List<PlanTask>, remote: List<PlanTask>): List<PlanTask> {
        val tasks = linkedMapOf<String, PlanTask>()
        (local + remote).forEach { incoming ->
            val present = tasks[incoming.id]
            if (present == null) {
                tasks[incoming.id] = incoming
            } else {
                val base = newer(present, incoming)
                tasks[incoming.id] = base.copy(
                    steps = mergeSteps(present.steps, incoming.steps, base.steps),
                    updatedAt = maxOf(present.updatedAt, incoming.updatedAt),
                )
            }
        }
        return tasks.values.sortedWith(compareByDescending<PlanTask> { it.updatedAt }.thenBy { it.id })
    }

    private fun mergeSteps(local: List<PlanStep>, remote: List<PlanStep>, preferredOrder: List<PlanStep>): List<PlanStep> {
        val steps = linkedMapOf<String, PlanStep>()
        (local + remote).forEach { incoming ->
            val present = steps[incoming.id]
            steps[incoming.id] = if (present == null) incoming else newer(present, incoming)
        }
        val positions = preferredOrder.mapIndexed { index, step -> step.id to index }.toMap()
        return steps.values.sortedWith(compareBy<PlanStep> { positions[it.id] ?: Int.MAX_VALUE }.thenBy { it.id })
    }

    private fun <T> newer(left: T, right: T): T where T : Any {
        val leftTime = when (left) { is PlanTask -> left.updatedAt; is PlanStep -> left.updatedAt; else -> 0L }
        val rightTime = when (right) { is PlanTask -> right.updatedAt; is PlanStep -> right.updatedAt; else -> 0L }
        return when {
            leftTime > rightTime -> left
            rightTime > leftTime -> right
            left.toString() >= right.toString() -> left
            else -> right
        }
    }
}

fun starterTasks(): List<PlanTask> = listOf(
    PlanTask(
        id = "launch-brief", title = "Finish launch brief", area = Area.WORK, horizon = Horizon.DAY,
        whenLabel = "9:00 AM", kind = TaskKind.FOCUS, lane = "Deep work",
        steps = listOf(
            PlanStep("brief-1", "Shape the opening story", 25, true),
            PlanStep("brief-2", "Add launch metrics", 20, true),
            PlanStep("brief-3", "Tighten recommendations", 30),
            PlanStep("brief-4", "Share with the team", 10),
        ),
    ),
    PlanTask(
        id = "groceries", title = "Weekly groceries", area = Area.PERSONAL, horizon = Horizon.DAY,
        whenLabel = "12:30 PM", kind = TaskKind.ERRAND, lane = "North loop",
        steps = listOf(
            PlanStep("grocery-1", "Review pantry and make list", 10, true),
            PlanStep("grocery-2", "Order staples for pickup", 10),
            PlanStep("grocery-3", "Collect order", 20),
        ),
    ),
    PlanTask(
        id = "dry-cleaning", title = "Pick up dry cleaning", area = Area.PERSONAL, horizon = Horizon.DAY,
        whenLabel = "1:00 PM", kind = TaskKind.ERRAND, lane = "North loop",
        steps = listOf(
            PlanStep("dry-1", "Confirm order is ready", 3),
            PlanStep("dry-2", "Collect on grocery route", 10),
        ),
    ),
    PlanTask(
        id = "design-review", title = "Design review with Maya", area = Area.WORK, horizon = Horizon.DAY,
        whenLabel = "2:30 PM", kind = TaskKind.ADMIN, lane = "Collaboration",
        steps = listOf(
            PlanStep("review-1", "Collect open decisions", 10, true),
            PlanStep("review-2", "Run review", 30),
            PlanStep("review-3", "Post decisions", 10),
        ),
    ),
    LocalTaskComposer.compose("Map next week's priorities", Area.WORK, Horizon.WEEK),
    LocalTaskComposer.compose("Refresh the home office", Area.PERSONAL, Horizon.MONTH),
    LocalTaskComposer.compose("Build a sustainable creative practice", Area.PERSONAL, Horizon.YEAR),
)
