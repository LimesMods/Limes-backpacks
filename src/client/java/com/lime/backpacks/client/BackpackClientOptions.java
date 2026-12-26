package com.lime.backpacks.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

final class BackpackClientOptions {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("limesbackpacks-client.properties");
    private static final String LANTERN_PHYSICS = "lanternPhysics";
    private static final String HIDE_WORN = "hideWornBackpack";
    private static final Properties OPTIONS = load();

    private BackpackClientOptions() {}

    static boolean lanternPhysics() {
        return !"false".equalsIgnoreCase(OPTIONS.getProperty(LANTERN_PHYSICS));
    }

    static void setLanternPhysics(boolean enabled) {
        save(LANTERN_PHYSICS, enabled);
    }

    static boolean hideWornBackpack() {
        return Boolean.parseBoolean(OPTIONS.getProperty(HIDE_WORN));
    }

    static void setHideWornBackpack(boolean hidden) {
        save(HIDE_WORN, hidden);
    }

    private static void save(String key, boolean enabled) {
        OPTIONS.setProperty(key, Boolean.toString(enabled));
        try {
            Files.createDirectories(FILE.getParent());
            try (var writer = Files.newBufferedWriter(FILE)) {
                OPTIONS.store(writer, "Lime's Backpacks client options");
            }
        } catch (IOException e) {
            LOGGER.warn("Could not save Lime's Backpacks client options", e);
        }
    }

    private static Properties load() {
        var options = new Properties();
        if (!Files.exists(FILE)) return options;
        try (var reader = Files.newBufferedReader(FILE)) {
            options.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Could not load Lime's Backpacks client options", e);
        }
        return options;
    }
}
