package dev.slne.surf.duels.paper.menu

import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.meta
import dev.slne.surf.duels.paper.util.lines
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack

/**
 * A small chest menu. Each instance belongs to one viewer, so it can hold per-player state and is rendered in the
 * viewer's language. Clicks are cancelled unless [onRawClick] decides otherwise.
 */
abstract class Menu(private val rows: Int) : InventoryHolder {
    private var created: Inventory? = null
    protected val inv: Inventory get() = created ?: error("Menu not opened yet")
    private val handlers = mutableMapOf<Int, (InventoryClickEvent) -> Unit>()

    override fun getInventory() = inv

    val size get() = rows * 9

    /** The title in the viewer's language. */
    protected abstract fun title(viewer: Player): Component

    fun set(slot: Int, item: ItemStack, handler: ((InventoryClickEvent) -> Unit)? = null) {
        inv.setItem(slot, item)
        if (handler != null) handlers[slot] = handler else handlers.remove(slot)
    }

    fun clear() {
        inv.clear()
        handlers.clear()
    }

    fun fillBorder() {
        val pane = filler()
        for (slot in 0 until size) {
            val row = slot / 9
            val column = slot % 9
            if (row == 0 || row == size / 9 - 1 || column == 0 || column == 8) {
                if (inv.getItem(slot) == null) set(slot, pane)
            }
        }
    }

    /** Fills [inv] before it is shown. */
    protected abstract fun render(viewer: Player)

    fun open(viewer: Player) {
        if (created == null) created = Bukkit.createInventory(this, size, title(viewer))
        clear()
        render(viewer)
        viewer.openInventory(inv)
    }

    fun rerender(viewer: Player) {
        clear()
        render(viewer)
    }

    /** Return true to let the click through (only used by editable menus). */
    open fun onRawClick(event: InventoryClickEvent): Boolean = false

    open fun onClose(viewer: Player) {}

    internal fun handle(event: InventoryClickEvent) {
        if (onRawClick(event)) return
        event.isCancelled = true
        if (event.clickedInventory != inv) return
        val handler = handlers[event.rawSlot] ?: return
        (event.whoClicked as? Player)?.let { it.playSound(it.location, Sound.UI_BUTTON_CLICK, 0.5f, 1f) }
        handler(event)
    }
}

object MenuListener : Listener {
    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        val menu = event.view.topInventory.holder as? Menu ?: return
        menu.handle(event)
    }

    @EventHandler
    fun onDrag(event: InventoryDragEvent) {
        val menu = event.view.topInventory.holder as? Menu ?: return
        if (menu is EditableMenu && event.rawSlots.all { menu.isEditable(it) }) return
        event.isCancelled = true
    }

    @EventHandler
    fun onClose(event: InventoryCloseEvent) {
        val menu = event.inventory.holder as? Menu ?: return
        (event.player as? Player)?.let { menu.onClose(it) }
    }
}

/** A menu with slots the viewer may rearrange. */
interface EditableMenu {
    fun isEditable(rawSlot: Int): Boolean
}

fun filler() = buildItem(Material.GRAY_STAINED_GLASS_PANE) {
    meta { isHideTooltip = true }
}

/**
 * A menu button. [lore] is one translated text; each of its line breaks starts a new lore line.
 */
fun menuItem(material: Material, name: Component, lore: Component? = null, amount: Int = 1): ItemStack =
    buildItem(material, amount.coerceIn(1, 99)) {
        meta {
            displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
            if (lore != null) lore(lore.lines())
            addItemFlags(*ItemFlag.entries.toTypedArray())
        }
    }

fun materialOf(name: String, fallback: Material = Material.IRON_SWORD) =
    Material.matchMaterial(name)?.takeIf { it.isItem && !it.isAir } ?: fallback
