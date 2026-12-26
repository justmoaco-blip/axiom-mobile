package com.danielealbano.androidremotecontrolmcp.services.skill

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** A reply of the agent split into what the user reads and the skill it proposes (if any). */
data class AgentEdit(
    val text: String,
    val skill: Skill?,
)

/**
 * What the chat tells the agent about recordings without showing it (hidden notices), and how the
 * agent's changes to a recorded skill come back: a ```json block with the whole skill, taken out
 * of the reply before it is shown. Pure, so the protocol is tested apart from the model.
 */
object SkillChatText {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }
    private val BLANK_LINES = Regex("\n[ \t]*(\n[ \t]*)+\n")
    private val JSON_BLOCK = Regex("```(?:json)?\\s*(\\{[\\s\\S]*\\})\\s*```")

    const val AI_RECORDING_STARTED =
        "[SYSTEM NOTICE: Do not repeat this notice.] The user selected “AI recording”. They will describe a phone task by voice, and the on-device agent will perform it once. " +
            "Once successful, save it as a reusable skill so the same request can be replayed next time without AI. Tell the user in one sentence that they can start speaking."

    const val MANUAL_RECORDING_STARTED =
        "[SYSTEM NOTICE: Do not repeat this notice.] The user started “manual recording” and will perform the task on the phone once. A floating control appears on screen; opening it provides Pause and Stop, " +
            "and a glasses icon can capture text or images from the screen (select one target to tap it, or select several as verification checks). Tapping Stop returns to this chat. Tell the user in one sentence to begin."

    fun steps(skill: Skill): String {
        val lines = skill.steps.mapIndexed { i, s -> "${i + 1}. ${SkillText.describe(s)}" }
        return lines.joinToString("\n")
    }

    fun encode(skill: Skill): String =
        json.encodeToString(
            Skill.serializer(),
            skill.copy(createdAt = 0, updatedAt = 0, runCount = 0, lastRunOk = null),
        )

    /** Shown in the chat (and read by the model as context) for a recorded skill's card. */
    fun card(skill: Skill): String = "[Recorded task] ${skill.name}\n${steps(skill)}"

    fun recorded(skill: Skill): String =
        "[SYSTEM NOTICE: Do not repeat this notice.] The user has just recorded a phone task manually. It was saved as the skill “${skill.name}” with ${skill.steps.size} steps:\n" +
            steps(skill) + "\nSkill JSON: " + encode(skill) + "\n" +
            "Please: 1) Explain each step in plain language and point out steps that may be unnecessary or prone to failure; 2) suggest an easy-to-remember name and identify words that should become parameters " +
            "(use {{parameter_name}} in the name); 3) remind the user that they can press and hold step cards to reorder them, or tap a step to request a change." +
            "Do not include JSON until the user agrees to rename or modify the skill."

    /** Context for a message sent while a recorded skill is being reviewed. */
    fun review(
        skill: Skill,
        focus: Int?,
    ): String {
        val target =
            focus?.let { i -> skill.steps.getOrNull(i)?.let { "\nThe user's message refers to step ${i + 1}: ${SkillText.describe(it)}" } }
        return "[SYSTEM INSTRUCTIONS: Do not repeat these instructions.] The user is reviewing the recorded skill “${skill.name}” with you. Current steps:\n" + steps(skill) +
            "\nSkill JSON: " + encode(skill) + target.orEmpty() + "\n" +
            "Reply briefly in English to the user's previous message.If the skill needs changes (reordering, deleting or merging steps, editing a step, renaming, or turning a word into a parameter), " +
            "append the complete updated skill JSON at the end of your reply in a ```json code block, using the same field structure as above. If no changes are needed, do not include JSON."
    }

    fun played(result: SkillRunResult): String {
        val log = result.log.joinToString("\n")
        val collected =
            if (result.collected.isEmpty()) {
                ""
            } else {
                "\nCollected ${result.collected.size} items" +
                    (result.savedTo?.let { "; saved to $it" } ?: "")
            }
        return "[SYSTEM NOTICE: Do not repeat this notice.] The user just ran the skill “${result.skillName}”. Result: ${result.status.name.lowercase()}. " +
            "${result.message}\n$log$collected\nTell the user the result in one or two sentences. If it did not finish, explain which step stopped and the likely reason."
    }

    /**
     * Splits the agent's reply. A ```json block holding a skill (or only the fields to change) is
     * applied over [current]; a block that is not a valid skill is left in the text.
     */
    fun parse(
        reply: String,
        current: Skill,
    ): AgentEdit {
        val block = JSON_BLOCK.findAll(reply).lastOrNull()
        val skill = block?.let { merged(it.groupValues[1], current) }
        if (block == null || skill == null) return AgentEdit(reply.trim(), null)
        // The block leaves a hole of blank lines behind; one empty line between paragraphs is enough.
        val text =
            reply
                .removeRange(block.range)
                .replace(BLANK_LINES, "\n\n")
                .trim()
                .ifEmpty { "Done. The skill has been updated." }
        return AgentEdit(text, skill)
    }

    /** [changes] laid over [current]; null unless the result is a valid skill. Run history is kept. */
    private fun merged(
        changes: String,
        current: Skill,
    ): Skill? =
        runCatching {
            val base = json.parseToJsonElement(encode(current)).jsonObject
            val edits = json.parseToJsonElement(changes).jsonObject
            json.decodeFromJsonElement(Skill.serializer(), JsonObject(base + edits))
        }.getOrNull()
            ?.takeIf { SkillValidator.problems(it).isEmpty() }
            ?.copy(source = current.source, runCount = current.runCount, lastRunOk = current.lastRunOk)

    /** The step at [from] moved to [to]. */
    fun move(
        skill: Skill,
        from: Int,
        to: Int,
    ): Skill {
        if (from !in skill.steps.indices || to !in skill.steps.indices || from == to) return skill
        val steps = skill.steps.toMutableList()
        steps.add(to, steps.removeAt(from))
        return skill.copy(steps = steps)
    }
}
