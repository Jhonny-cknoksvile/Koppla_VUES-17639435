package com.playermap.mod;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.concurrent.Executors;

/**
 * Lightweight HTTP server embedded in the mod.
 *
 * Endpoints:
 *   GET /players   – returns JSON array of all online players with position + dimension
 *   GET /health    – simple liveness check
 *
 * No WebSocket is used so it never conflicts with an existing WS server on the same JVM.
 */
public class PlayerMapHttpServer {

    private final MinecraftServer minecraftServer;
    private final String bindAddress;
    private final int port;
    private final String allowedOrigins;

    private HttpServer server;

    public PlayerMapHttpServer(MinecraftServer minecraftServer,
                               String bindAddress,
                               int port,
                               String allowedOrigins) {
        this.minecraftServer = minecraftServer;
        this.bindAddress = bindAddress;
        this.port = port;
        this.allowedOrigins = allowedOrigins;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
        server.createContext("/players", new PlayersHandler());
        server.createContext("/health",  new HealthHandler());
        // Use a small thread pool – player-map polling is lightweight
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.start();
    }

    public void stop() {
        if (server != null) {
            server.stop(1);
        }
    }

    // -------------------------------------------------------------------------
    // Handler: GET /players
    // -------------------------------------------------------------------------
    private class PlayersHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendResponse(exchange, 405, "text/plain", "Method Not Allowed");
                return;
            }

            Collection<ServerPlayerEntity> players =
                    minecraftServer.getPlayerManager().getPlayerList();

            StringBuilder json = new StringBuilder();
            json.append("[");
            boolean first = true;
            for (ServerPlayerEntity player : players) {
                if (!first) json.append(",");
                first = false;

                String name     = escapeJson(player.getName().getString());
                double x        = player.getX();
                double y        = player.getY();
                double z        = player.getZ();
                float  yaw      = player.getYaw();
                String dim      = player.getWorld().getRegistryKey().getValue().toString();
                int    health   = (int) player.getHealth();
                int    maxHp    = (int) player.getMaxHealth();
                String gameMode = player.interactionManager.getGameMode().getName();

                json.append("{")
                    .append("\"name\":\"").append(name).append("\",")
                    .append("\"x\":").append(String.format("%.2f", x)).append(",")
                    .append("\"y\":").append(String.format("%.2f", y)).append(",")
                    .append("\"z\":").append(String.format("%.2f", z)).append(",")
                    .append("\"yaw\":").append(String.format("%.1f", yaw)).append(",")
                    .append("\"dimension\":\"").append(escapeJson(dim)).append("\",")
                    .append("\"health\":").append(health).append(",")
                    .append("\"maxHealth\":").append(maxHp).append(",")
                    .append("\"gameMode\":\"").append(escapeJson(gameMode)).append("\"")
                    .append("}");
            }
            json.append("]");

            // Also inject server tick rate so the map can adapt its poll interval
            // We wrap the array in an object for forward-compatibility
            String body = "{\"players\":" + json + ",\"tps\":" +
                          String.format("%.1f", getAverageTps()) +
                          ",\"timestamp\":" + System.currentTimeMillis() + "}";

            setCorsHeaders(exchange);
            sendResponse(exchange, 200, "application/json", body);
        }
    }

    // -------------------------------------------------------------------------
    // Handler: GET /health
    // -------------------------------------------------------------------------
    private class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            setCorsHeaders(exchange);
            sendResponse(exchange, 200, "application/json",
                    "{\"status\":\"ok\",\"timestamp\":" + System.currentTimeMillis() + "}");
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void setCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", allowedOrigins);
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
    }

    private void sendResponse(HttpExchange exchange, int code, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * Returns a rough average TPS based on the last 100 ticks.
     * Falls back to 20.0 if the server is not yet tracking tick times.
     */
    private double getAverageTps() {
        long[] tickTimes = minecraftServer.getTickTimes();
        if (tickTimes == null || tickTimes.length == 0) return 20.0;
        long avg = 0;
        for (long t : tickTimes) avg += t;
        avg /= tickTimes.length;
        // tickTimes are in nanoseconds; 50_000_000 ns = 50 ms = 20 TPS
        double msPerTick = avg / 1_000_000.0;
        return Math.min(20.0, 1000.0 / Math.max(msPerTick, 1.0));
    }

    /** Minimal JSON string escaping. */
    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
