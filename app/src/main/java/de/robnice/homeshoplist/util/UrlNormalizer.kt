package de.robnice.homeshoplist.util

fun normalizeHaUrl(input: String): String {
    val url = input.trim()
    if (url.isBlank()) return ""

    val normalized = when {
        url.startsWith("https://", ignoreCase = true) -> "https://" + url.substringAfter("://")
        url.startsWith("http://", ignoreCase = true) -> "http://" + url.substringAfter("://")
        else -> "https://$url"
    }

    return normalized.trimEnd('/') + "/"
}
