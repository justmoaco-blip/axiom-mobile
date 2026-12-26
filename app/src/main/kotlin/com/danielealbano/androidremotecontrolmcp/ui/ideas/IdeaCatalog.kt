package com.danielealbano.androidremotecontrolmcp.ui.ideas

/** A ready-to-send request. [packageName] is the app it needs, or null when it needs none. */
data class Idea(
    val text: String,
    val packageName: String? = null,
)

data class IdeaCategory(
    val title: String,
    val ideas: List<Idea>,
)

/**
 * Ready-made requests shown as suggestion chips on an empty chat. Requests that need an app are
 * only offered when that app is installed, so a tap never leads to a dead end.
 */
object IdeaCatalog {
    private const val CHROME = "com.android.chrome"
    private const val WHATSAPP = "com.whatsapp"
    private const val MAPS = "com.google.android.apps.maps"

    val categories: List<IdeaCategory> =
        listOf(
            IdeaCategory(
                title = "Food & local services",
                ideas =
                    listOf(
                        Idea("Search Chrome for food delivery options near me", CHROME),
                        Idea("Find restaurants near me in Maps", MAPS),
                        Idea("Search for a nearby pharmacy", CHROME),
                    ),
            ),
            IdeaCategory(
                title = "Shopping",
                ideas =
                    listOf(
                        Idea("Search for a budget smartphone under ₦100,000", CHROME),
                        Idea("Compare prices for a 64 GB memory card", CHROME),
                        Idea("Draft a WhatsApp message to a seller", WHATSAPP),
                    ),
            ),
            IdeaCategory(
                title = "Study & learning",
                ideas =
                    listOf(
                        Idea("Search for JAMB 2027 Physics past questions", CHROME),
                        Idea("Find a clear explanation of vectors and scalars", CHROME),
                        Idea("Open my notes and find my study plan"),
                    ),
            ),
            IdeaCategory(
                title = "Communication",
                ideas =
                    listOf(
                        Idea("Draft a polite WhatsApp reply to a contact", WHATSAPP),
                        Idea("Find an unread message in WhatsApp", WHATSAPP),
                    ),
            ),
            IdeaCategory(
                title = "Phone controls",
                ideas =
                    listOf(
                        Idea("Open Camera and take a photo"),
                        Idea("Open Photos and show my recent pictures"),
                        Idea("Open Settings and increase screen brightness"),
                        Idea("Open Wi-Fi settings"),
                    ),
            ),
        )

    /** Categories reduced to ideas whose app is installed; categories left empty are dropped. */
    fun available(isInstalled: (String) -> Boolean): List<IdeaCategory> =
        categories
            .map { category -> category.copy(ideas = category.ideas.filter { it.isAvailable(isInstalled) }) }
            .filter { it.ideas.isNotEmpty() }

    /** First idea of each available category, for the empty-chat suggestion chips. */
    fun quickStarts(
        isInstalled: (String) -> Boolean,
        limit: Int = DEFAULT_QUICK_STARTS,
    ): List<Idea> = available(isInstalled).map { it.ideas.first() }.take(limit)

    private fun Idea.isAvailable(isInstalled: (String) -> Boolean): Boolean = packageName?.let(isInstalled) ?: true

    private const val DEFAULT_QUICK_STARTS = 4
}
