package dev.slne.surf.duels.paper.menu

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.duels.core.common.model.DuelMode
import dev.slne.surf.duels.core.common.model.KitLayout
import dev.slne.surf.duels.core.common.service.DuelsPlayerDataService
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.ProfileCache
import dev.slne.surf.duels.paper.kit.KitItems
import dev.slne.surf.duels.paper.kit.KitZoneService
import dev.slne.surf.duels.paper.plugin
import dev.slne.surf.duels.paper.util.formatDateTime
import dev.slne.surf.duels.paper.util.language
import dev.slne.surf.duels.paper.util.msg
import dev.slne.surf.duels.paper.util.tr
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/** The lobby kit item: layouts of mode kits and the own kits. */
class KitsHubMenu : Menu(3) {
    override fun title(viewer: Player) = viewer.tr("menu.kits.title")

    override fun render(viewer: Player) {
        set(11, menuItem(Material.CHEST, viewer.tr("menu.kits.layouts-name"), viewer.tr("menu.kits.layouts-lore"))) {
            LayoutModesMenu().open(viewer)
        }
        set(13, menuItem(Material.BOOK, viewer.tr("menu.kits.help-name"), viewer.tr("menu.kits.help-lore")))
        set(15, menuItem(Material.ENDER_CHEST, viewer.tr("menu.kits.own-name"), viewer.tr("menu.kits.own-lore"))) {
            KitSlotsMenu.open(viewer)
        }
        fillBorder()
    }
}

/**
 * The custom kit slots. In the kit zone: left click saves, right click loads, shift + right click deletes. Outside
 * of it the kits can only be viewed.
 */
class KitSlotsMenu : Menu(6) {
    companion object {
        fun open(player: Player) = KitSlotsMenu().open(player)
    }

    override fun title(viewer: Player) = viewer.tr("menu.kit-slots.title")

    override fun render(viewer: Player) {
        val slots = ProfileCache.slotCount(viewer)
        val inZone = KitZoneService.isInZone(viewer.uniqueId)
        val kits = ProfileCache[viewer.uniqueId]?.kits.orEmpty().associateBy { it.slot }
        val shown = maxOf(slots, (kits.keys.maxOrNull() ?: -1) + 1).coerceAtMost(45)
        val language = viewer.language()

        for (slot in 0 until shown) {
            val kit = kits[slot]
            val locked = slot >= slots
            val number = slot + 1
            val item = when {
                locked -> menuItem(Material.BARRIER, viewer.tr("menu.kit-slots.locked-name", "slot" to number),
                    if (kit != null) viewer.tr("menu.kit-slots.locked-lore-kit", "kit" to kit.name) else viewer.tr("menu.kit-slots.locked-lore"))

                kit == null -> menuItem(Material.LIGHT_GRAY_DYE, viewer.tr("menu.kit-slots.empty-name", "slot" to number),
                    viewer.tr(if (inZone) "menu.kit-slots.empty-lore-zone" else "menu.kit-slots.empty-lore"))

                else -> menuItem(materialOf(kit.iconMaterial), viewer.tr("menu.kit-slots.kit-name", "kit" to kit.name), viewer.tr(
                    if (inZone) "menu.kit-slots.kit-lore-zone" else "menu.kit-slots.kit-lore",
                    "slot" to number,
                    "rules" to (DefinitionCache.mode(kit.baseModeId)?.displayName ?: kit.baseModeId),
                    "date" to kit.updatedAt.formatDateTime(language),
                ))
            }

            set(slot, item) { event ->
                if (kit != null && event.click == ClickType.SHIFT_RIGHT) {
                    viewer.closeInventory()
                    KitZoneService.delete(viewer, slot)
                    return@set
                }
                if (locked) return@set
                when {
                    inZone && event.isLeftClick -> BaseModeMenu(slot, kit?.baseModeId).open(viewer)
                    inZone && event.isRightClick && kit != null -> {
                        viewer.closeInventory()
                        KitZoneService.load(viewer, slot)
                    }

                    !inZone && kit != null -> KitPreviewMenu(kit.name, KitItems.deserialize(kit.items)).open(viewer)
                }
            }
        }

        set(49, menuItem(Material.BOOK, viewer.tr("menu.kit-slots.info-name", "slots" to slots),
            viewer.tr(if (inZone) "menu.kit-slots.info-lore-zone" else "menu.kit-slots.info-lore")))
    }
}

/** Picks the mode whose rules a custom kit is played with, then saves the kit. */
class BaseModeMenu(private val slot: Int, private val current: String?) : Menu(4) {
    override fun title(viewer: Player) = viewer.tr("menu.base-mode.title", "slot" to slot + 1)

    override fun render(viewer: Player) {
        set(4, menuItem(Material.BOOK, viewer.tr("menu.base-mode.help-name"), viewer.tr("menu.base-mode.help-lore")))
        DefinitionCache.modes().filter { it.enabled }.take(14).forEachIndexed { index, mode ->
            val rules = mode.rules
            fun yesNo(value: Boolean) = viewer.tr(if (value) "common.yes" else "common.no")
            val breaking = when {
                rules.allowBreak -> viewer.tr("common.yes")
                rules.breakOnlyPlaced && rules.allowBuild -> viewer.tr("menu.base-mode.break-placed")
                else -> viewer.tr("common.no")
            }
            set(10 + index % 7 + (index / 7) * 9, menuItem(
                materialOf(mode.iconMaterial),
                viewer.tr(if (mode.id == current) "menu.base-mode.mode-name-current" else "menu.base-mode.mode-name", "mode" to mode.displayName),
                viewer.tr(
                    "menu.base-mode.mode-lore",
                    "build" to yesNo(rules.allowBuild), "break" to breaking, "explosions" to yesNo(rules.allowExplosions),
                    "regeneration" to yesNo(rules.naturalRegeneration),
                ),
            )) {
                viewer.closeInventory()
                KitZoneService.save(viewer, slot, mode, null)
            }
        }
        fillBorder()
    }
}

/** Read-only view of kit contents. */
class KitPreviewMenu(private val kitName: String, private val items: List<ItemStack>) : Menu(6) {
    override fun title(viewer: Player) = viewer.tr("menu.kit-preview.title", "kit" to kitName)

    override fun render(viewer: Player) {
        // Rows 0-2 storage 9-35, row 3 hotbar, row 5 armor and offhand
        for (index in 9 until 36) set(index - 9, items[index])
        for (index in 0 until 9) set(27 + index, items[index])
        for (index in 0 until 4) set(45 + index, items[39 - index])
        set(50, items[40])
        for (slot in 36 until 45) set(slot, filler())
        set(49, filler())
    }
}

/** Lists the modes whose kit layout can be edited. */
class LayoutModesMenu : Menu(4) {
    override fun title(viewer: Player) = viewer.tr("menu.layouts.title")

    override fun render(viewer: Player) {
        set(4, menuItem(Material.BOOK, viewer.tr("menu.layouts.help-name"), viewer.tr("menu.layouts.help-lore")))
        DefinitionCache.playableModes().take(14).forEachIndexed { index, mode ->
            val custom = ProfileCache.layout(viewer.uniqueId, mode) != null
            set(10 + index % 7 + (index / 7) * 9, menuItem(materialOf(mode.iconMaterial),
                viewer.tr("menu.layouts.mode-name", "mode" to mode.displayName),
                viewer.tr(if (custom) "menu.layouts.mode-lore-custom" else "menu.layouts.mode-lore-default"))) {
                LayoutEditorMenu(mode).open(viewer)
            }
        }
        fillBorder()
    }
}

/**
 * Rearranges a mode kit. Rows 0-2 are the inventory, row 3 the hotbar; items can only be swapped, never taken
 * out. Each item carries its original kit slot, so the result is a permutation of the kit.
 */
class LayoutEditorMenu(private val mode: DuelMode) : Menu(6), EditableMenu {
    private val slotKey = NamespacedKey("surf-duels", "kit_slot")
    private val allowedActions = setOf(InventoryAction.PICKUP_ALL, InventoryAction.PLACE_ALL, InventoryAction.SWAP_WITH_CURSOR)

    override fun isEditable(rawSlot: Int) = rawSlot in 0 until KitLayout.STORAGE_SLOTS

    override fun title(viewer: Player) = viewer.tr("menu.layout-editor.title", "mode" to mode.displayName)

    override fun render(viewer: Player) {
        val bytes = mode.kitItems ?: return
        val items = KitItems.deserialize(bytes)
        val layout = ProfileCache.layout(viewer.uniqueId, mode)
        fillEditor(items, layout?.slots ?: (0 until KitLayout.STORAGE_SLOTS).toList())

        for (slot in 36 until 45) set(slot, filler())
        set(45, menuItem(Material.LIME_CONCRETE, viewer.tr("menu.layout-editor.save-name"), viewer.tr("menu.layout-editor.save-lore"))) {
            save(viewer)
        }
        set(47, menuItem(Material.ORANGE_CONCRETE, viewer.tr("menu.layout-editor.reset-name"), viewer.tr("menu.layout-editor.reset-lore"))) {
            fillEditor(items, (0 until KitLayout.STORAGE_SLOTS).toList())
        }
        set(49, menuItem(Material.BOOK, viewer.tr("menu.layout-editor.help-name"), viewer.tr("menu.layout-editor.help-lore")))
        set(53, menuItem(Material.BARRIER, viewer.tr("menu.layout-editor.cancel-name"))) { viewer.closeInventory() }
        for (slot in listOf(46, 48, 50, 51, 52)) set(slot, filler())
    }

    /** Editor slot → kit storage slot: rows 0-2 are storage 9-35, row 3 the hotbar 0-8. */
    private fun storageIndexOf(editorSlot: Int) = if (editorSlot < 27) editorSlot + 9 else editorSlot - 27

    private fun fillEditor(items: List<ItemStack>, layout: List<Int>) {
        for (editorSlot in 0 until KitLayout.STORAGE_SLOTS) {
            val origin = layout[storageIndexOf(editorSlot)]
            val item = items[origin].clone()
            if (!item.isEmpty) item.editPersistentDataContainer { it.set(slotKey, PersistentDataType.INTEGER, origin) }
            inv.setItem(editorSlot, item.takeUnless { it.isEmpty })
        }
    }

    override fun onRawClick(event: InventoryClickEvent): Boolean {
        val inTop = event.clickedInventory == inv
        if (inTop && isEditable(event.rawSlot) && event.action in allowedActions) return true
        if (!inTop && event.action == InventoryAction.NOTHING) return true
        return false
    }

    override fun onClose(viewer: Player) {
        // An item left on the cursor goes back into the first free editor slot
        val cursor = viewer.itemOnCursor
        if (!cursor.isEmpty && cursor.persistentDataContainer.has(slotKey)) {
            val free = (0 until KitLayout.STORAGE_SLOTS).firstOrNull { inv.getItem(it) == null }
            if (free != null) inv.setItem(free, cursor)
            viewer.setItemOnCursor(null)
        }
    }

    private fun save(viewer: Player) {
        val layout = MutableList(KitLayout.STORAGE_SLOTS) { -1 }
        for (editorSlot in 0 until KitLayout.STORAGE_SLOTS) {
            val origin = inv.getItem(editorSlot)?.persistentDataContainer?.get(slotKey, PersistentDataType.INTEGER)
            if (origin != null) layout[storageIndexOf(editorSlot)] = origin
        }
        if (!viewer.itemOnCursor.isEmpty) {
            viewer.msg("layout.cursor-not-empty")
            return
        }
        // Empty kit slots fill the empty layout slots in order
        val unused = ((0 until KitLayout.STORAGE_SLOTS).toSet() - layout.filter { it >= 0 }.toSet()).sorted().iterator()
        for (index in layout.indices) if (layout[index] < 0) layout[index] = unused.next()

        val kitLayout = KitLayout(viewer.uniqueId, mode.id, mode.kitRevision, layout)
        if (!kitLayout.valid) {
            viewer.msg("layout.invalid")
            return
        }
        viewer.closeInventory()
        plugin.launch {
            runCatching { DuelsPlayerDataService.saveLayout(kitLayout) }.getOrElse {
                viewer.msg("layout.save-failed")
                return@launch
            }
            ProfileCache.update(viewer.uniqueId) { profile ->
                profile.copy(layouts = profile.layouts.filter { it.modeId != mode.id } + kitLayout)
            }
            viewer.msg("layout.saved", "mode" to mode.displayName)
        }
    }
}
