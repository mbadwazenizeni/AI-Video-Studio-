package com.aivideostudio.app.core.model

/** A bundled sticker image that can be dropped onto the timeline as an overlay. */
data class Sticker(val id: String, val label: String, val assetPath: String)

/**
 * Bundled sticker library (P2.4). Assets live under `assets/stickers/` and are
 * copied into the workspace when added, so they behave like any imported overlay
 * (free transform, keyframes, opacity). Pure catalog; JVM-testable.
 */
object StickerCatalog {
    val ALL: List<Sticker> = listOf(
        Sticker("heart", "Heart", "stickers/heart.png"),
        Sticker("star", "Star", "stickers/star.png"),
        Sticker("lightning", "Lightning", "stickers/lightning.png"),
        Sticker("arrow", "Arrow", "stickers/arrow.png"),
        Sticker("bubble", "Speech bubble", "stickers/bubble.png"),
        Sticker("new_badge", "NEW badge", "stickers/new_badge.png"),
    )

    fun byId(id: String): Sticker? = ALL.firstOrNull { it.id == id }
}
