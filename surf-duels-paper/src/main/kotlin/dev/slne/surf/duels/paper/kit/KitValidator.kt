package dev.slne.surf.duels.paper.kit

import dev.slne.surf.duels.paper.duelsConfig
import io.papermc.paper.datacomponent.DataComponentTypes
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack

/**
 * Checks that a custom kit only holds vanilla-legal items: no blacklisted types, no over-enchants or enchantments
 * the item cannot have, no custom attributes or data, no oversized stacks.
 */
object KitValidator {
    /** One problem: a translation key (without `duels.`) and its placeholders. */
    class Problem(val key: String, vararg val placeholders: Pair<String, Any?>) {
        override fun equals(other: Any?) = other is Problem && other.key == key && other.placeholders.contentEquals(placeholders)
        override fun hashCode() = key.hashCode() * 31 + placeholders.contentHashCode()
    }

    @Suppress("UnstableApiUsage")
    private val forbiddenComponents = listOf(
        DataComponentTypes.ATTRIBUTE_MODIFIERS,
        DataComponentTypes.CUSTOM_NAME,
        DataComponentTypes.LORE,
        DataComponentTypes.CUSTOM_MODEL_DATA,
        DataComponentTypes.UNBREAKABLE,
        DataComponentTypes.CAN_BREAK,
        DataComponentTypes.CAN_PLACE_ON,
        DataComponentTypes.BLOCK_DATA,
        DataComponentTypes.CONTAINER,
        DataComponentTypes.BUNDLE_CONTENTS,
        DataComponentTypes.ITEM_MODEL,
        DataComponentTypes.CONSUMABLE,
        DataComponentTypes.FOOD,
        DataComponentTypes.TOOL,
        DataComponentTypes.WEAPON,
        DataComponentTypes.EQUIPPABLE,
        DataComponentTypes.DEATH_PROTECTION,
        DataComponentTypes.MAX_STACK_SIZE,
        DataComponentTypes.MAX_DAMAGE,
    )

    /** The problems of [items], empty if the kit is valid. */
    @Suppress("UnstableApiUsage")
    fun validate(items: List<ItemStack>): List<Problem> {
        val config = duelsConfig.kits
        val problems = mutableListOf<Problem>()

        items.forEachIndexed { slot, item ->
            if (item.isEmpty) return@forEachIndexed
            val type = item.type
            val name = type.name
            val where = "slot" to slot + 1
            val itemName = "item" to Component.translatable(type.translationKey())

            if (name in config.blacklist || config.blacklistSuffixes.any { name.endsWith(it) }) {
                problems += Problem("kit.problem.blacklisted", where, itemName)
                return@forEachIndexed
            }

            if (item.amount > type.maxStackSize) {
                problems += Problem("kit.problem.stack", where, itemName, "max" to type.maxStackSize)
            }

            for ((enchantment, level) in item.enchantments) {
                val enchantmentName = "enchantment" to Component.translatable(enchantment.translationKey())
                if (level > enchantment.maxLevel) {
                    problems += Problem("kit.problem.enchant-level", where, itemName, enchantmentName, "level" to level, "max" to enchantment.maxLevel)
                }
                if (!enchantment.canEnchantItem(item.withoutEnchantments())) {
                    problems += Problem("kit.problem.enchant-item", where, itemName, enchantmentName)
                }
            }

            val enchants = item.enchantments.keys.toList()
            for (i in enchants.indices) for (j in i + 1 until enchants.size) {
                if (enchants[i].conflictsWith(enchants[j])) {
                    problems += Problem(
                        "kit.problem.enchant-conflict", where, itemName,
                        "first" to Component.translatable(enchants[i].translationKey()),
                        "second" to Component.translatable(enchants[j].translationKey()),
                    )
                }
            }

            for (component in forbiddenComponents) {
                if (item.isDataOverridden(component)) {
                    problems += Problem("kit.problem.data", where, itemName, "data" to component.key().value())
                }
            }
        }

        return problems.distinct()
    }

    private fun ItemStack.withoutEnchantments(): ItemStack =
        clone().also { copy -> copy.enchantments.keys.forEach { copy.removeEnchantment(it) } }
}
