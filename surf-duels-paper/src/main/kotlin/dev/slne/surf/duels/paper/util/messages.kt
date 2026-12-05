package dev.slne.surf.duels.paper.util

import dev.slne.surf.duels.api.tier.Tier
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val zone = ZoneId.of("Europe/Berlin")
private val germanFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
private val englishFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

fun Long.formatDateTime(language: String): String =
    Instant.ofEpochMilli(this).atZone(zone).format(if (language == "de") germanFormatter else englishFormatter)

fun Tier.color(): TextColor = when (this) {
    Tier.UNPLACED -> NamedTextColor.GRAY
    Tier.LT3, Tier.LT2, Tier.LT1 -> TextColor.color(0x8BC34A)
    Tier.MT3, Tier.MT2, Tier.MT1 -> TextColor.color(0x29B6F6)
    Tier.HT3, Tier.HT2 -> TextColor.color(0xAB47BC)
    Tier.HT1 -> TextColor.color(0xFFB300)
}

/** The tier's short name (`LT3` … `HT1`, `-` while unplaced) in its colour. */
fun Tier.component(): Component = Component.text(shortName, color(), TextDecoration.BOLD)

fun Int.signed() = if (this >= 0) "+$this" else toString()
