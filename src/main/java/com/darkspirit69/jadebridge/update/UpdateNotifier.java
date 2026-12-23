package com.darkspirit69.jadebridge.update;

import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Presents compatibility-aware update results to administrators and command senders. */
public final class UpdateNotifier {

    private static final String PROJECT_URL = "https://modrinth.com/project/jadebridge";

    private final JavaPlugin plugin;
    private final UpdateService updateService;

    public UpdateNotifier(JavaPlugin plugin) {
        this.plugin = plugin;
        this.updateService = new UpdateService(plugin);
    }

    private volatile String lastState = "not checked yet";

    /** Last observed state line for the status view (thread-safe snapshot). */
    public String stateLine() {
        return lastState;
    }

    public void notifyIfUpdateAvailable(Player player) {
        updateService.checkForPlayer(player, result -> {
            String installed = plugin.getPluginMeta().getVersion();
            if (!result.hasRelease() || !updateService.isNewer(result.latestVersion(), installed)) {
                return;
            }
            sendUpdateAvailableDetails(player, installed, result);
        });
    }

    public void close() {
        updateService.close();
    }

    public void checkNow(CommandSender sender) {
        checkNow(sender, null);
    }

    /**
     * Sends only the clickable Modrinth project link — the status-GUI update
     * slot fires this, so the chat component is byte-identical to the one
     * {@code /jadebridge version} shows for a release.
     */
    public void sendUpdateLink(CommandSender sender) {
        sender.sendMessage(updateLink(PROJECT_URL, null));
    }

    /**
     * Runs the cached async check and reports to the sender; {@code stateSink}
     * (when present) receives the one-line state for the status view.
     */
    public void checkNow(CommandSender sender, java.util.function.Consumer<String> stateSink) {
        updateService.checkForSender(sender, result -> {
            sendVersionResult(sender, result);
            lastState = stateForResult(result);
            if (stateSink != null) {
                stateSink.accept(lastState);
            }
        });
    }

    /** One-line honest state derived from the last result, for {@code /jadebridge status}. */
    static String stateForResult(UpdateResult result) {
        return switch (result.status()) {
            case UNSUPPORTED_MINECRAFT -> "unavailable (server Minecraft version outside the supported range)";
            case CHECK_FAILED -> "unavailable (could not reach Modrinth)";
            case NO_COMPATIBLE_RELEASE -> "no release published yet for this Minecraft";
            case RELEASE_FOUND -> "latest known release: v" + result.latestVersion()
                    + " (Minecraft " + result.supportedMinecraftVersion() + ")";
        };
    }

    private void sendVersionResult(CommandSender sender, UpdateResult result) {
        String installed = plugin.getPluginMeta().getVersion();
        String serverMc = result.supportedMinecraftVersion() != null
                ? result.supportedMinecraftVersion()
                : updateService.serverMinecraftVersion();

        sender.sendMessage(Component.text(
                "Current version: v" + installed + " (Minecraft " + (serverMc == null || serverMc.isBlank() ? "unknown" : serverMc) + ")",
                NamedTextColor.GOLD));

        switch (result.status()) {
            case UNSUPPORTED_MINECRAFT -> sender.sendMessage(Component.text(
                    "update check: unavailable (could not determine a supported server Minecraft"
                            + " version for update checks).",
                    NamedTextColor.RED));
            case CHECK_FAILED -> sender.sendMessage(Component.text(
                    "update check: unavailable (could not check Modrinth for JadeBridge updates"
                            + " compatible with Minecraft " + serverMc + ").",
                    NamedTextColor.RED));
            case NO_COMPATIBLE_RELEASE -> sender.sendMessage(Component.text(
                    "No stable Modrinth release of JadeBridge is published yet for Minecraft " + serverMc + ".",
                    NamedTextColor.YELLOW));
            case RELEASE_FOUND -> {
                if (!updateService.isNewer(result.latestVersion(), installed)) {
                    sender.sendMessage(Component.text(
                            "JadeBridge is up to date for Minecraft " + result.supportedMinecraftVersion() + ".",
                            NamedTextColor.GREEN));
                    return;
                }
                sendUpdateAvailableDetails(sender, installed, result);
            }
        }
    }

    private void sendUpdateAvailableDetails(CommandSender recipient, String installed, UpdateResult result) {
        int versionsBehind = updateService.countVersionsBehind(result, installed);
        recipient.sendMessage(Component.text(
                "JadeBridge is " + versionsBehind + " " + versionWord(versionsBehind)
                        + " behind (v" + installed + " -> v" + result.latestVersion()
                        + " for Minecraft " + result.supportedMinecraftVersion() + ").",
                NamedTextColor.GOLD));
        recipient.sendMessage(Component.text(
                "Artifact: " + result.primaryJarFilename(),
                NamedTextColor.YELLOW));
        String targetUrl = result.versionPageUrl() != null ? result.versionPageUrl()
                : (result.downloadUrl() != null ? result.downloadUrl() : PROJECT_URL);
        recipient.sendMessage(updateLink(targetUrl, result.downloadUrl()));
    }

    private static String versionWord(int count) {
        return count == 1 ? "version" : "versions";
    }

    private static Component updateLink(String url, String directDownloadUrl) {
        Component link = Component.text(url, NamedTextColor.AQUA)
                .clickEvent(ClickEvent.openUrl(url));
        if (directDownloadUrl != null && !directDownloadUrl.equals(url)) {
            link = link.hoverEvent(HoverEvent.showText(
                    Component.text("Direct JAR: " + directDownloadUrl, NamedTextColor.GRAY)));
        }
        return link;
    }
}
