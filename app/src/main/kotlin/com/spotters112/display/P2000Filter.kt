package com.spotters112.display

object P2000Filter {

    private val allowedPlaces = listOf(
        "kaatsheuvel",
        "sprang-capelle",
        "sprang capelle",
        "waalwijk",
        "de moer"
    )

    private val streetSuffixRegex = Regex(
        """\b[a-zà-öø-ÿ0-9\-']+(straat|laan|weg|plein|hof|kade|dijk|singel|steeg|baan|pad|plantsoen|markt|gracht|boulevard|dreef|ring|allee)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isRelevantAlert(rawText: String): Boolean {
        val cleaned = normalize(rawText)
        if (cleaned.isBlank()) return false

        val hasAllowedPlace = allowedPlaces.any { place -> cleaned.contains(place) }
        if (!hasAllowedPlace) return false

        return hasStreetName(rawText)
    }

    fun hasStreetName(text: String): Boolean {
        return streetSuffixRegex.containsMatchIn(text)
    }

    fun normalize(text: String): String {
        return text
            .lowercase()
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
