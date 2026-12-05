package dev.slne.surf.duels.paper.util

import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import dev.slne.surf.duels.api.match.MatchType
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextDecoration
import java.util.*
import java.util.logging.Logger

/** The translation namespace of the plugin: every key lives in `i18n/duels/<language>.yml`. */
const val I18N_NAMESPACE = "duels"

private fun full(key: String) = "$I18N_NAMESPACE.$key"

/** [key] (without the `duels.` prefix) in the language of this audience. */
fun Audience.tr(key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslationsApi.translate(this, full(key), *placeholders)

/** Sends [key] (without the `duels.` prefix) in the language of this audience. */
fun Audience.msg(key: String, vararg placeholders: Pair<String, Any?>) =
    sendMessage(tr(key, *placeholders))

/** [key] (without the `duels.` prefix) in [language]. */
fun tr(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslationsApi.translate(language, full(key), *placeholders)

/** [key] (without the `duels.` prefix) in the language of the player [uuid]. */
fun tr(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslationsApi.translate(uuid, full(key), *placeholders)

fun Audience.language(): String = SurfTranslationsApi.language(this)

/** A translated button that runs [command] when clicked, with a translated hover. */
fun Audience.button(key: String, command: String, hoverKey: String? = null, vararg placeholders: Pair<String, Any?>): Component {
    var component = tr(key, *placeholders).clickEvent(ClickEvent.runCommand(command))
    if (hoverKey != null) component = component.hoverEvent(tr(hoverKey, *placeholders))
    return component
}

/** The translated name of a match type. */
fun Audience.typeName(type: MatchType): Component = tr("match-type.${type.name.lowercase()}")

fun registerDuelsTranslations(classLoader: ClassLoader, logger: Logger) {
    when (val result = SurfTranslationsApi.registerTranslations(I18N_NAMESPACE, classLoader)) {
        is TranslationRegistration.Registered -> result.warnings.forEach { logger.warning("Translation problem: $it") }
        else -> logger.severe("Translations of $I18N_NAMESPACE not registered: $result")
    }
}

/**
 * Splits a component at its line breaks, keeping the styles. Used for item lore, which is one translation key with
 * one line per line break.
 */
fun Component.lines(): List<Component> {
    val lines = mutableListOf<MutableList<Component>>(mutableListOf())

    fun walk(component: Component, parentStyle: Style) {
        val style = component.style().merge(parentStyle, Style.Merge.Strategy.IF_ABSENT_ON_TARGET)
        if (component is TextComponent) {
            val parts = component.content().split('\n')
            parts.forEachIndexed { index, part ->
                if (index > 0) lines += mutableListOf<Component>()
                if (part.isNotEmpty()) lines.last() += Component.text(part, style)
            }
        } else {
            lines.last() += component.children(emptyList()).style(style)
        }
        component.children().forEach { walk(it, style) }
    }
    walk(this, Style.empty())

    return lines.map { parts ->
        Component.text().append(parts).build().decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
    }
}
