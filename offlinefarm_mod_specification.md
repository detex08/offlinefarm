# Project Specification: OfflineFarm (Fabric Mod)

## 1. Core Objective & Hard Rules
Build a lightweight, **server-side** Minecraft Fabric mod that calculates offline crop yield mathematically and inserts items into chests when a player logs back in.

### Strict Architectural Guardrails (DO NOT VIOLATE)
* **NO Tick or Entity Simulation:** Never fast-forward world ticks, simulate random block ticks, trigger redstone/pistons, or simulate minecarts. All offline production must be calculated using simple arithmetic on player join.
* **NO External APIs or AI Calls:** Do not add HTTP clients, LLM integrations, or async web calls. Use Minecraft's native Brigadier command system.
* **Environment Compatibility:** Set `"environment": "*"` in `fabric.mod.json` using only server-safe Minecraft/Fabric APIs (`net.minecraft.server.*`, `net.fabricmc.fabric.api.event.lifecycle.*`, `net.fabricmc.fabric.api.networking.*`, `net.fabricmc.fabric.api.command.*`). This allows the `.jar` to run on a dedicated server (like exaroton) without requiring clients to install it, while also working in Singleplayer.
* **Target Version:** Match the exact Minecraft and Fabric Loader versions already configured in `gradle.properties` (targeting Minecraft 26.1+ / latest Fabric Loom setup).

---

## 2. Smart Engine Workarounds (Critical Minecraft Edge Cases)
1. **Count Base Stalks Only:** When scanning the bounding box for sugarcane, only count a `Blocks.SUGAR_CANE` block if the block directly below it (`pos.down()`) is **not** `Blocks.SUGAR_CANE`. This prevents a 3-block-tall stalk from being counted as 3 separate plants.
2. **Force-Load Box Chunks Before Reading:** On server startup / player join, chunks inside the saved bounding box may not be loaded yet. Call `world.getChunk(chunkX, chunkZ)` for every chunk intersecting the bounding box before scanning blocks or accessing chest inventories.
3. **Double-Chest Safe Inventory Insertion:** Do not cast `BlockEntity` directly to `Inventory` for chests, or items may only fill half of a double chest. Use `ChestBlock.getInventory((ChestBlock) state.getBlock(), world, pos, true)` (and deduplicate double-chest inventory references) so both halves fill properly.
4. **Overflow Protection:** If all chests inside the bounding box become completely full during insertion, discard the remaining calculated items silently instead of dropping item entities on the ground.
5. **UTC Epoch Timestamps Only:** Never parse local timezone strings (like IST or AM/PM). Use `System.currentTimeMillis()` for all duration math to avoid midnight rollover and server-timezone bugs.

---

## 3. Data Persistence (`world/data/offline_farm.json`)
Store state per world save inside `<world_dir>/data/offline_farm.json` using Gson (bundled with Minecraft):

```json
{
  "dimension": "minecraft:overworld",
  "pos1": [0, 64, 0],
  "pos2": [10, 70, 10],
  "armedDurationSeconds": 0,
  "offlineStartEpochMillis": 0
}
```

* Save immediately whenever `pos1`, `pos2`, `run`, or login catch-up modifies the state.
* Reset `armedDurationSeconds` and `offlineStartEpochMillis` to `0` immediately after distributing items on join so a farm never triggers twice or runs when players forget to arm it.

---

## 4. Lifecycle Events & Yield Math

### A. Disarm / Arm Window (`ServerPlayConnectionEvents.DISCONNECT` & `ServerLifecycleEvents.SERVER_STOPPING`)
* When the last online player disconnects (`server.getCurrentPlayerCount() <= 1` during disconnect) or the server stops:
  * If `armedDurationSeconds > 0` and `offlineStartEpochMillis == 0`, set `offlineStartEpochMillis = System.currentTimeMillis()` and save JSON.
  * If `armedDurationSeconds <= 0`, ensure `offlineStartEpochMillis = 0` and save JSON (auto-off fallback if players forget to run the command).

### B. Catch-Up Calculation (`ServerPlayConnectionEvents.JOIN`)
* When a player joins, check if `armedDurationSeconds > 0` and `offlineStartEpochMillis > 0`:
  1. Compute elapsed offline time:
     ```java
     long now = System.currentTimeMillis();
     long rawElapsedSeconds = Math.max(0L, (now - offlineStartEpochMillis) / 1000L);
     long effectiveSeconds = Math.min(rawElapsedSeconds, armedDurationSeconds);
     ```
  2. Resolve the target `ServerWorld` from `dimension` (`overworld`, `the_nether`, or `the_end`).
  3. Load chunks covering `[minX..maxX, minZ..maxZ]` and scan all blocks inside the bounding box:
     * Count valid base `SUGAR_CANE` plants (`plantCount`).
     * Collect all valid chest `Inventory` instances (`chestInventories`).
  4. Calculate item yield (vanilla sugarcane averages ~1 growth every ~1,080 seconds, or `~0.000926` items/sec per plant):
     ```java
     int totalItems = (int) Math.floor(plantCount * 0.000926 * effectiveSeconds);
     ```
  5. Insert `Items.SUGAR_CANE` stacks (max 64 per slot) across `chestInventories` until `totalItems` reaches `0` or all slots are full.
  6. Reset `armedDurationSeconds = 0` and `offlineStartEpochMillis = 0`, save JSON, and send a confirmation chat message to the joining player showing items generated and effective time calculated.

---

## 5. Brigadier Commands
Register under `/offlinefarm` with `.requires(source -> true)` so any member on a private server can operate it without needing OP permissions:

* `/offlinefarm pos1` — Sets corner 1 to the player's current block position and saves the player's current dimension ID.
* `/offlinefarm pos2` — Sets corner 2 to the player's current block position, immediately scans the box, and replies with detected base sugarcane plant count and chest count.
* `/offlinefarm run <hours>` — Float/integer argument (`0.5` to `24.0`). Sets `armedDurationSeconds = (long) (hours * 3600)` and confirms the farm is armed for the next offline session.
* `/offlinefarm cancel` — Resets `armedDurationSeconds = 0` and `offlineStartEpochMillis = 0`.
* `/offlinefarm status` — Displays configured dimension, box coordinates, currently detected plant/chest counts, and armed hours.

---

## 6. Deliverables Required from Agent
1. Complete Fabric mod source files (`OfflineFarmMod.java`, `FarmState.java`, `FarmCalculator.java`, `FarmCommands.java`).
2. Updated `fabric.mod.json` with `"environment": "*"` and proper entrypoint registration.
3. Clean Gradle build (`./gradlew build`) producing the final `.jar` in `build/libs/`.