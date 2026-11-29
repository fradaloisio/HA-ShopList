package de.robnice.homeshoplist.model

/**
 * What the phone does with a list chosen on the watch. The choice can arrive much later (the
 * watch had no connection), so the list may have been switched on the phone or deleted since.
 */
enum class WatchListSelection {
    /** Newer than the phone's own choice: switch. */
    APPLY,

    /** The phone already shows this list. */
    SAME,

    /** The list was switched on the phone after that: the phone's choice stays. */
    OUTDATED,

    /** The list does not exist (anymore): the phone's choice stays. */
    UNKNOWN;

    companion object {
        fun of(
            currentEntity: String?,
            selectedAt: Long,
            knownEntities: Collection<String>,
            watchEntity: String,
            watchSelectedAt: Long
        ): WatchListSelection = when {
            watchEntity == currentEntity -> SAME
            // Without any known lists there is nothing to compare with
            knownEntities.isNotEmpty() && watchEntity !in knownEntities -> UNKNOWN
            watchSelectedAt > selectedAt -> APPLY
            else -> OUTDATED
        }
    }
}
