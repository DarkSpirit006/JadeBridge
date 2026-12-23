package com.darkspirit69.jadebridge.universal;

import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * The ONE status-GUI listener (C10 Part 3). It reacts only to inventories
 * opened through {@link StatusGui} (identity marker), so no other server
 * inventory — chests, hoppers, our own fixtures — is affected:
 *
 * <ul>
 *   <li>clicks and drags on a status inventory are cancelled (no item can be
 *       moved, taken, shift-clicked or dropped out of it);</li>
 *   <li>the update slot ({@link StatusGui#UPDATE_SLOT}) sends the clickable
 *       update link in chat (wired per era to the same component as
 *       {@code UpdateNotifier});</li>
 *   <li>the close slot ({@link StatusGui#CLOSE_SLOT}) closes the inventory;</li>
 *   <li>every other slot is a no-op — the click stays cancelled.</li>
 * </ul>
 *
 * <p>One listener class, registered once per artifact tree (the universal
 * bootstrap on adapter eras, the payload plugin on payload eras — they never
 * coexist). Folia-safe: inventory events fire on the owning region thread and
 * every action here is local to that thread.
 */
public final class StatusGuiListener implements Listener {

    private final Consumer<Player> updateAction;

    /** @param updateAction runs on the update slot; sends the update link to the player. */
    public StatusGuiListener(Consumer<Player> updateAction) {
        this.updateAction = updateAction;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!StatusGui.isStatusInventory(top)) {
            return;
        }
        // Cancel every click while a status inventory is open — including
        // bottom-inventory clicks that would shift items into it.
        event.setCancelled(true);
        if (event.getClickedInventory() != top || event.getWhoClicked() == null) {
            return;
        }
        int slot = event.getSlot();
        if (slot == StatusGui.UPDATE_SLOT && event.getWhoClicked() instanceof Player player) {
            updateAction.accept(player);
        } else if (slot == StatusGui.CLOSE_SLOT) {
            event.getWhoClicked().closeInventory();
        }
        // Any other slot: no-op (already cancelled).
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (StatusGui.isStatusInventory(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        StatusGui.unmarkOpened(event.getInventory());
    }
}
