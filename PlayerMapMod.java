package com.playermap.mod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class PlayerMapMod implements ModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger("playermap");

    // Default configuration – overridden by playermap.properties if present
    private static int httpPort = 8123;
    private static String httpBind = "0.0.0.0";
    private static String allowedOrigins = "*";

    private PlayerMapHttpServer httpServer;

    @Override
    public void onInitialize() {
        loadConfig();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            httpServer = new PlayerMapHttpServer(server, httpBind, httpPort, allowedOrigins);
            try {
                httpServer.start();
                LOGGER.info("[PlayerMap] HTTP API started on {}:{}", httpBind, httpPort);
            } catch (IOException e) {
                LOGGER.error("[PlayerMap] Failed to start HTTP server: {}", e.getMessage());
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (httpServer != null) {
                httpServer.stop();
                LOGGER.info("[PlayerMap] HTTP API stopped.");
            }
        });
    }

    private void loadConfig() {
        Properties props = new Properties();
        // Try loading from the game's config/ directory first, fall back to bundled defaults
        try (InputStream in = PlayerMapMod.class.getResourceAsStream("/playermap.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            LOGGER.warn("[PlayerMap] Could not read playermap.properties, using defaults.");
        }

        try {
            httpPort = Integer.parseInt(props.getProperty("playermap.http.port", "8123").trim());
        } catch (NumberFormatException e) {
            LOGGER.warn("[PlayerMap] Invalid port in config, defaulting to 8123.");
            httpPort = 8123;
        }

        httpBind = props.getProperty("playermap.http.bind", "0.0.0.0").trim();
        allowedOrigins = props.getProperty("playermap.allowed.origins", "*").trim();
    }
}
