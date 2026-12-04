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
    private static final Properties OPTIONS = load();

    private BackpackClientOptions() {}

    static boolean lanternPhysics() {
        return !"false".equalsIgnoreCase(OPTIONS.getProperty(LANTERN_PHYSICS));
    }

    static void setLanternPhysics(boolean enabled) {
        OPTIONS.setProperty(LANTERN_PHYSICS, Boolean.toString(enabled));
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
