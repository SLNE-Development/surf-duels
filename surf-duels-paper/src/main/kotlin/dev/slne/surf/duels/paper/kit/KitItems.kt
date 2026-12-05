package dev.slne.surf.duels.paper.kit

import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.model.KitEffect
import dev.slne.surf.duels.core.common.model.KitLayout
import net.kyori.adventure.key.Key
import org.bukkit.Registry
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect

/**
 * A kit's 41 slots in player inventory order: 0-35 storage (0-8 hotbar), 36-39 armor (boots to helmet), 40 offhand.
 */
object KitItems {
    const val SIZE = 41

    fun capture(player: Player): ByteArray = serialize(player.inventory.contents.map { it ?: ItemStack.empty() })

    fun serialize(items: List<ItemStack>): ByteArray {
        val padded = List(SIZE) { index -> items.getOrNull(index)?.clone() ?: ItemStack.empty() }
        return ItemStack.serializeItemsAsBytes(padded)
    }

    fun deserialize(bytes: ByteArray): List<ItemStack> {
        val items = ItemStack.deserializeItemsFromBytes(bytes).toList()
        return List(SIZE) { index -> items.getOrNull(index) ?: ItemStack.empty() }
    }

    /** Applies [layout] to the storage slots of [items]; armor and offhand stay. */
    fun arrange(items: List<ItemStack>, layout: KitLayout?): List<ItemStack> {
        if (layout == null || !layout.valid) return items
        return List(SIZE) { index ->
            if (index < KitLayout.STORAGE_SLOTS) items[layout.slots[index]] else items[index]
        }
    }

    /** Clears [player] and gives them [items] and [effects]. */
    fun give(player: Player, items: List<ItemStack>, effects: List<KitEffect> = emptyList()) {
        resetState(player)
        player.inventory.contents = items.map { it.clone() }.toTypedArray()
        effects.forEach { effect ->
            val type = Registry.MOB_EFFECT.get(Key.key(effect.effectKey)) ?: return@forEach
            player.addPotionEffect(PotionEffect(type, effect.durationTicks, effect.amplifier))
        }
        player.updateInventory()
    }

    fun giveMode(player: Player, mode: DuelMode, layout: KitLayout?) {
        val bytes = mode.kitItems ?: return
        give(player, arrange(deserialize(bytes), layout), mode.kitEffects)
    }

    fun captureEffects(player: Player) = player.activePotionEffects.map {
        KitEffect(it.type.key.asString(), it.amplifier, it.duration)
    }

    /** Empty inventory, full health and food, no effects, no fire, no fall distance. */
    fun resetState(player: Player) {
        player.inventory.clear()
        player.setItemOnCursor(null)
        player.openInventory.topInventory.let { if (it.holder == null) it.clear() }
        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
        player.health = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)?.value ?: 20.0
        player.foodLevel = 20
        player.saturation = 20f
        player.exhaustion = 0f
        player.fireTicks = 0
        player.fallDistance = 0f
        player.arrowsInBody = 0
        player.level = 0
        player.exp = 0f
    }
}
