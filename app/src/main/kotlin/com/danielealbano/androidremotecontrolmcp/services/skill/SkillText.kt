package com.danielealbano.androidremotecontrolmcp.services.skill

/** One-line Chinese descriptions of steps, for the editor, run logs and tool results. */
object SkillText {
    /** [appName]: the app's name for a package, when the caller can look it up (shown instead of the package). */
    fun describe(
        step: SkillStep,
        appName: (String) -> String? = { null },
    ): String =
        when (step) {
            is SkillStep.Launch -> {
                describeLaunch(step, appName(step.packageName))
            }

            is SkillStep.Tap -> {
                describeTap(step)
            }

            is SkillStep.Image -> {
                val what = step.label.ifBlank { "this image" }
                if (step.tap) "Tap image “$what”" else "Verify that image “$what” is visible on screen"
            }

            is SkillStep.Collect -> {
                "Scroll to the bottom and collect the list (up to ${step.maxItems} items)"
            }

            is SkillStep.Type -> {
                if (step.target == null) "Enter “${step.text}”" else "Enter “${step.text}” in “${describe(step.target)}”"
            }

            is SkillStep.Verify -> {
                "Verify that “${step.text}” is visible on screen" + if (step.ocr) "(use screenshot text recognition if needed)" else ""
            }

            is SkillStep.Wait -> {
                "Wait for “${describe(step.target)}” to appear"
            }

            is SkillStep.Scroll -> {
                if (step.direction == SkillScrollDirection.DOWN) "Scroll down" else "Scroll up"
            }

            SkillStep.Back -> {
                "Go back"
            }

            is SkillStep.HandOver -> {
                "Hand over to you" + if (step.reason.isBlank()) "" else ": ${step.reason}"
            }
        }

    private fun describeLaunch(
        step: SkillStep.Launch,
        name: String?,
    ): String = if (step.uri.isNullOrBlank()) "Open “${name ?: step.packageName}”" else "Open link ${step.uri}"

    private fun describeTap(step: SkillStep.Tap): String =
        when {
            step.ocr -> "Tap “${describe(step.target)}” (locate text in screenshot)"
            step.optional -> "Tap “${describe(step.target)}” if it appears"
            else -> "Tap “${describe(step.target)}”"
        }

    fun describe(selector: NodeSelector): String =
        selector.text?.takeIf { it.isNotBlank() }
            ?: selector.resourceId?.substringAfter(":id/")?.takeIf { it.isNotBlank() }
            ?: selector.className?.substringAfterLast('.')
            ?: "?"

    /** The literal texts of a step that could become a parameter (typed text, a tapped label). */
    fun literals(step: SkillStep): List<String> =
        when (step) {
            is SkillStep.Tap -> listOfNotNull(step.target.text)
            is SkillStep.Type -> listOf(step.text)
            is SkillStep.Verify -> listOf(step.text)
            else -> emptyList()
        }.filter { it.isNotBlank() && SkillParams.namesIn(it).isEmpty() }
}
