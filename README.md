# PlayerMap – Fabric Mod + Live HTML Map

## What it does
- A Fabric mod for Minecraft 1.21.1 that starts a **tiny HTTP server** inside the game server
- The HTTP server exposes `/players` as a JSON endpoint – no WebSocket used
- A standalone `map.html` page polls that endpoint and renders all online players on an interactive canvas map

---

## Files

```
playermap/
├── build.gradle                          Gradle build file
├── settings.gradle
├── gradle.properties
├── map.html                              ← The live map page (open in any browser)
└── src/main/
    ├── java/com/playermap/mod/
    │   ├── PlayerMapMod.java             Mod entrypoint
    │   └── PlayerMapHttpServer.java      Built-in HTTP server
    └── resources/
        ├── fabric.mod.json
        └── playermap.properties          Default config (port, bind address, CORS)
```

---

## Building the mod

**Requirements:** Java 21, Gradle 8+

```bash
cd playermap
./gradlew build          # Linux/macOS
gradlew.bat build        # Windows
```

The compiled JAR will be at:
```
build/libs/playermap-1.0.0.jar
```

---

## Installing

1. Drop `playermap-1.0.0.jar` into your server's `mods/` folder
2. Also make sure `fabric-api` is in `mods/` (required dependency)
3. Start the server – you'll see in the console:
   ```
   [PlayerMap] HTTP API started on 0.0.0.0:8123
   ```

---

## Configuration

Edit `src/main/resources/playermap.properties` before building, or copy it next
to the JAR as `playermap.properties` (the mod checks its classpath):

| Key                         | Default       | Description                               |
|-----------------------------|---------------|-------------------------------------------|
| `playermap.http.port`       | `8123`        | HTTP port for the player-data API         |
| `playermap.http.bind`       | `0.0.0.0`     | IP address to bind (use `127.0.0.1` for local-only) |
| `playermap.allowed.origins` | `*`           | CORS `Access-Control-Allow-Origin` header |

**If your server is public**, set `playermap.allowed.origins` to the exact URL
of the machine hosting `map.html`, e.g. `https://mysite.example.com`.

---

## API endpoints

| Method | Path       | Response                                        |
|--------|------------|-------------------------------------------------|
| GET    | `/players` | JSON `{ players: [...], tps: 19.8, timestamp: 1234567890 }` |
| GET    | `/health`  | `{ status: "ok", timestamp: ... }`              |

### Example `/players` response

```json
{
  "players": [
    {
      "name": "Steve",
      "x": 128.50,
      "y": 64.00,
      "z": -512.30,
      "yaw": 180.0,
      "dimension": "minecraft:overworld",
      "health": 18,
      "maxHealth": 20,
      "gameMode": "survival"
    }
  ],
  "tps": 19.9,
  "timestamp": 1712345678901
}
```

---

## Using the map page

1. Open `map.html` in any modern browser (Chrome/Firefox/Edge)
2. Set **API URL** in the top bar to `http://<your-server-ip>:8123`
3. Player dots appear on the canvas. Features:
   - **Pan** – click and drag
   - **Zoom** – scroll wheel or +/− buttons
   - **Reset** – ⌖ button resets view to world origin
   - **Click a dot** (or a sidebar card) to focus a player
   - **Dimension filter** tabs – All / Overworld / Nether / End
   - **Refresh interval** selector – 1 s / 2 s / 5 s / 10 s
   - HP arc around each dot; direction indicator triangle
   - Hover tooltip showing exact coordinates and health

> You can host `map.html` on any static file server (nginx, GitHub Pages, etc.)
> or just open it locally as a file.

---

## Firewall note

Open port `8123` (TCP inbound) on your server firewall/security-group so the browser
can reach the API. If the map page is hosted on the same machine as the Minecraft
server you can use `http://localhost:8123` and keep the port closed externally.

---

## Why no WebSocket?

The mod uses only plain HTTP polling. This means:
- It **never conflicts** with any existing WebSocket server on the same JVM
- No extra libraries are needed – `com.sun.net.httpserver` ships with every JDK 11+
- Poll interval is configurable (default 2 s) so bandwidth is minimal
