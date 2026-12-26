package com.danielealbano.androidremotecontrolmcp.services.remote.hooks

import com.danielealbano.androidremotecontrolmcp.services.chat.ChatMessage
import com.danielealbano.androidremotecontrolmcp.services.remote.RemoteItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Where a goal stands. */
enum class GoalState {
    /** The agent is on a round. */
    WORKING,

    /** The round ended; the phone's model is checking it against the criteria. */
    JUDGING,

    /** The agent stopped on a usage limit, a busy model or a crash; waiting for it to carry on. */
    INTERRUPTED,
    DONE,
    STOPPED,
    OUT_OF_ROUNDS,
    OUT_OF_TIME,

    /** The check itself could not be made, or the next round could not be sent. */
    FAILED,
    ;

    val active: Boolean get() = this == WORKING || this == JUDGING || this == INTERRUPTED
}

/** 「跑到达成为止」 for one agent on one computer. */
@Serializable
data class GoalRun(
    val id: String,
    val computerId: String,
    val computerName: String,
    val agentId: String,
    val agentName: String,
    val goal: String,
    val criteria: String,
    val maxRounds: Int,
    /** Epoch millis after which no new round is started. */
    val deadline: Long,
    val startedAt: Long,
    val updatedAt: Long,
    val round: Int = 1,
    val state: GoalState = GoalState.WORKING,
    /** What the last check found still missing (told to the agent), or why it stopped. */
    val missing: String = "",
    /** Why it paused or stopped, when that is not [missing]. */
    val note: String = "",
)

/** What the phone's model said about one round. */
data class Verdict(
    val done: Boolean,
    val missing: String,
)

/** The words said to the agent and to the checking model, and reading the check's answer. Pure. */
object GoalJudge {
    private const val REPLY_MAX = 6000
    private const val MISSING_MAX = 400
    private const val FIRST_ROUND = "(This is the first round; there is no previous evaluation feedback.)"
    private const val UNCLEAR = "The remaining work is unclear. Check each success criterion one by one."
    private val json = Json { ignoreUnknownKeys = true }

    fun kickoff(
        goal: String,
        criteria: String,
    ): String =
        "[Goal mode] Goal: $goal\nSuccess criteria: $criteria\n" +
            "Continue until every criterion is met. At the end of each round, explain what you did, what evidence supports it, and what remains."

    fun followUp(
        round: Int,
        missing: String,
    ): String = "[Goal mode, round $round] Not complete yet: $missing\nContinue. When you stop, explain what you did, what evidence supports it, and what remains."

    /** What the phone's model is asked about [run]'s latest round, with what it found missing last time. */
    fun messages(
        run: GoalRun,
        reply: String,
    ): List<ChatMessage> {
        val system =
            "You are an evaluator. Judge whether the goal was met according to the success criteria, based only on the agent’s reply for this round. " +
                "The agent saying it is done is not evidence. Check the results and evidence against every criterion; if the evidence does not clearly satisfy a criterion, mark the goal as incomplete. " +
                "Return only JSON, with no extra text: {\"done\": true or false, \"missing\": \"what remains, in one or two sentences, written directly to the agent\"}"
        val before = if (run.missing.isBlank()) FIRST_ROUND else "The previous evaluation found this still missing: ${run.missing}"
        val user =
            "Goal: ${run.goal}\nSuccess criteria: ${run.criteria}\nThis is round ${run.round}. $before\n\n" +
                "Agent reply for this round:\n${reply.takeLast(REPLY_MAX)}"
        return listOf(ChatMessage("system", system), ChatMessage("user", user))
    }

    /** The check's answer, or null when it is not the JSON asked for. */
    fun verdict(answer: String): Verdict? {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        val body = if (start in 0 until end) answer.substring(start, end + 1) else ""
        val node = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        val done = node?.flag("done") ?: return null
        val missing =
            node["missing"]
                ?.jsonPrimitive
                ?.contentOrNull
                .orEmpty()
                .trim()
                .take(MISSING_MAX)
        return Verdict(done, if (done) "" else missing.ifBlank { UNCLEAR })
    }

    private fun JsonObject.flag(key: String): Boolean? {
        val value = runCatching { get(key)?.jsonPrimitive }.getOrNull()
        return value?.booleanOrNull
    }

    /** The agent's last answer in full: its pieces share one message id. */
    fun lastReply(items: List<RemoteItem>): String {
        val answers = items.filterIsInstance<RemoteItem.Assistant>()
        val id = answers.lastOrNull()?.messageId ?: return ""
        return answers.takeLastWhile { it.messageId == id }.joinToString("") { it.text }
    }
}
