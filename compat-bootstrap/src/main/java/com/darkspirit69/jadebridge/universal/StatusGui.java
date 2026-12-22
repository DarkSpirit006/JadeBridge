package com.darkspirit69.jadebridge.universal;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Chest status GUI for the legacy eras (1.21.0-1.21.11).
 *
 * <p>Compiled once against the spigot-api surface every 1.21.x runtime shares
 * (the C8 legacy parity pattern) and never invoked on 26.x — the 26.x eras
 * provide their own renderers compiled against their exact bundles. The
 * inventory is created and opened on the player's own scheduler, which is the
 * Folia-safe path on every supported runtime. Any linkage or API failure
 * degrades to {@code false} so the caller falls back to the text form.
 */
public final class StatusGui {

    private StatusGui() {
    }

    /**
     * Builds and opens the 27-slot chest. MUST run on the player's owning
     * region thread — the era adapter hops there first (the bootstrap compiles
     * against spigot-api, which has no Folia-safe entity scheduler, and the
     * Bukkit global scheduler throws on Folia). Any linkage or API failure
     * degrades to false so the caller falls back to the text form.
     */
    public static boolean openNow(Player player, StatusModel model) {
        if (player == null || model == null) {
            return false;
        }
        try {
            Inventory inventory = Bukkit.createInventory(null, 27, model.title());
            fill(inventory, model);
            player.openInventory(inventory);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static void fill(Inventory inventory, StatusModel model) {
        set(inventory, 4, Material.PAPER, model.pluginName() + " " + model.pluginVersion(),
                List.of(model.artifactLine()));
        set(inventory, 10, Material.RECOVERY_COMPASS, model.tupleLine(),
                List.of("adapter: " + model.adapterLabel(), "era: " + model.eraLabel()));
        set(inventory, 12, Material.CLOCK, "update",
                List.of(model.updateState()));
        set(inventory, 13, Material.PLAYER_HEAD, "sessions (Jade handshake)",
                List.of(sessionsLine(model)));
        set(inventory, 14, Material.HOPPER, "providers",
                providerLore(model));
        set(inventory, 16, Material.REDSTONE, "debug / uptime",
                List.of("debug: " + (model.debugState() == null
                                ? "not tracked on this era" : model.debugState()),
                        "uptime: " + StatusModel.formatUptime(model.uptimeMillis())));
        set(inventory, 21, Material.LIME_STAINED_GLASS_PANE, "works (evidence-backed)",
                model.works());
        set(inventory, 23, Material.RED_STAINED_GLASS_PANE, "doesn't work / not verified",
                model.doesNotWork());
    }

    static String sessionsLine(StatusModel model) {
        return model.sessions() >= 0
                ? Integer.toString(model.sessions())
                : "not tracked on this era";
    }

    static List<String> providerLore(StatusModel model) {
        List<String> lore = new ArrayList<>();
        lore.add(StatusModel.providerLine("block", model.blockProviderCount(), model.blockProviders()));
        lore.add(StatusModel.providerLine("entity", model.entityProviderCount(), model.entityProviders()));
        return lore;
    }

    private static void set(Inventory inventory, int slot, Material material,
            String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        inventory.setItem(slot, item);
    }
}
