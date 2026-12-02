package com.example.core

/**
 * Enforces respectful visual guidelines for Islamic documentaries and Sacred Figure Visual Protection.
 * Prevents generation prompts from depicting faces of Prophet Muhammad (PBUH), Ali (RA),
 * and optionally other prophets, Ahl al-Bayt, and Companions, redirecting visuals toward
 * silhouettes, architecture, landscapes, calligraphy, maps, props, and light rays.
 */
object SacredFigureGuard {

    data class GuardResult(
        val wasModified: Boolean,
        val sanitizedPrompt: String,
        val negativeAdditions: String,
        val notice: String
    )

    private val sacredPatterns = listOf(
        "prophet muhammad",
        "muhammad pbuh",
        "rasulullah",
        "holy prophet",
        "imam ali",
        "hazrat ali",
        "ali ibn abi talib",
        "caliph ali",
        "caliph",
        "prophet",
        "messenger of allah",
        "nabi",
        "rasul",
        "sahaba",
        "companion",
        "abu bakr",
        "umar ibn",
        "uthman",
        "aisha",
        "fatimah",
        "husayn",
        "hasan ibn",
        "jesus",
        "isa",
        "moses",
        "musa",
        "abraham",
        "ibrahim"
    )

    private val faceTerms = listOf(
        "face of",
        "portrait of",
        "close up face",
        "facial features",
        "looking at camera"
    )

    fun enforce(
        prompt: String,
        existingNegative: String = "",
        sacredProtectionEnabled: Boolean = true,
        strictCompanionsProtection: Boolean = true
    ): GuardResult {
        if (!sacredProtectionEnabled) {
            return GuardResult(
                wasModified = false,
                sanitizedPrompt = prompt,
                negativeAdditions = existingNegative,
                notice = ""
            )
        }

        val lower = prompt.lowercase()
        val matchedSacred = sacredPatterns.any { lower.contains(it) }
        val matchedFace = faceTerms.any { lower.contains(it) }

        val mandatoryNegative = "human faces, depiction of prophets, depiction of sacred figures, close-up portrait of religious figures, disrespectful imagery"
        val combinedNegative = if (existingNegative.isBlank()) mandatoryNegative else "$existingNegative, $mandatoryNegative"

        return if (matchedSacred || matchedFace || strictCompanionsProtection) {
            val basePrompt = prompt.trim()
            val sanitized = if (matchedSacred) {
                "Respectful symbolic Islamic historical visual: atmospheric desert horizon, historic mosque architecture, radiant golden light rays, Arabic calligraphy motif, ancient parchment map, or distant back-facing silhouette with zero visible faces. Context: $basePrompt. NO faces of Prophet Muhammad (PBUH), Ali (RA), or sacred figures."
            } else {
                "$basePrompt, respectful cinematic composition, no depiction of sacred faces, focus on architecture, landscape, calligraphy, and light"
            }
            GuardResult(
                wasModified = matchedSacred || matchedFace,
                sanitizedPrompt = sanitized,
                negativeAdditions = combinedNegative,
                notice = if (matchedSacred) {
                    "Sacred Figure Visual Protection applied: redirected to symbolic architecture, landscape, calligraphy, and silhouette framing."
                } else {
                    "Sacred Figure Visual Protection active."
                }
            )
        } else {
            GuardResult(
                wasModified = false,
                sanitizedPrompt = prompt,
                negativeAdditions = combinedNegative,
                notice = "Sacred Figure Visual Protection active."
            )
        }
    }
}
