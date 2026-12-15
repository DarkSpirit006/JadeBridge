package com.darkspirit69.jadebridge;

import com.darkspirit69.jadebridge.session.SessionSettings;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

public final class Settings implements SessionSettings {

    private volatile boolean enabled = true;
    private volatile boolean debug;
    private volatile boolean bStatsEnabled = true;
    private volatile int blockRequestLimit = 20;
    private volatile int entityRequestLimit = 20;
    private volatile int positionDeviation = 21;
    private volatile Map<ResourceId, Object> configOverrides = Map.of();

    public void load(JavaPlugin plugin) {
        plugin.reloadConfig();
        var config = plugin.getConfig();
        enabled = config.getBoolean("enabled", true);
        debug = config.getBoolean("debug", false);
        bStatsEnabled = config.getBoolean("bstats.enabled", true);
        blockRequestLimit = clamp(config.getInt("rate-limit.block-requests", 20));
        entityRequestLimit = clamp(config.getInt("rate-limit.entity-requests", 20));
        positionDeviation = Math.max(0, config.getInt("max-position-deviation", 21));
        configOverrides = readOverrides(config.getConfigurationSection("config-overrides"), plugin.getLogger());
    }

    private static int clamp(int value) {
        return Math.max(1, value);
    }

    private static Map<ResourceId, Object> readOverrides(ConfigurationSection section, Logger logger) {
        if (section == null) {
            return Map.of();
        }
        Map<ResourceId, Object> values = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            try {
                ResourceId id = ResourceId.parse(key);
                Object value = section.getValues(false).get(key);
                if (value instanceof Boolean || value instanceof Number || value instanceof String) {
                    values.put(id, value);
                } else {
                    throw new IllegalArgumentException("not a boolean, number or string");
                }
            } catch (Exception e) {
                logger.warning("Ignoring invalid config override '" + key + "': " + e.getMessage());
            }
        }
        return Collections.unmodifiableMap(values);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isDebug() {
        return debug;
    }

    public boolean isBStatsEnabled() {
        return bStatsEnabled;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    public int blockRequestLimit() {
        return blockRequestLimit;
    }

    public int entityRequestLimit() {
        return entityRequestLimit;
    }

    public int positionDeviation() {
        return positionDeviation;
    }

    public Map<ResourceId, Object> configOverrides() {
        return configOverrides;
    }
}
