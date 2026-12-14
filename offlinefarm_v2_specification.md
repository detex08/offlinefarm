# Project Specification: OfflineFarm V2 (Fabric Mod)

## 1. Core Objective & Upgrade Scope
Upgrade **OfflineFarm** from a single-zone sugarcane calculator into a multi-zone, multi-farm, Modrinth-ready Fabric mod with a native **Mod Menu** configuration screen, client-server state syncing, 10 dedicated farm yield calculators, virtual XP banking, and expanded storage detection.

### Strict Architectural Guardrails (DO NOT VIOLATE)
* **NO Tick or Entity Simulation:** Never fast-forward world ticks, simulate random block ticks, trigger redstone/pistons, or spawn/simulate entities. All offline yields and XP must be computed via deterministic arithmetic on player join.
* **Client/Server Split Safety (`"environment": "*"`):**
  * Register the main mod entrypoint in `fabric.mod.json` under `"main"` (server-safe logic, commands, persistence, math, networking).
  * Register the client UI and Mod Menu integration strictly under `"client"` and `"modmenu"` entrypoints so a dedicated server (e.g., exaroton) boots cleanly without loading client-only rendering classes (`net.minecraft.client.*`).
  * Declare `"modmenu"` as an **optional** dependency (`"suggests": { "modmenu": "*" }`) in `fabric.mod.json` so the mod still runs even if Mod Menu is absent.
* **Target Version:** Match the exact Minecraft (`26.2`) and Fabric Loader/API versions already configured in `gradle.properties` and `build.gradle`.
* **Parked for V3 (DO NOT IMPLEMENT YET):** Do **not** implement live rate calibration (`/offlinefarm calibrate`) or natural-language command parsing in V2.

---

## 2. Multi-Zone Data Persistence (`world/data/offline_farm.json`)
Replace the single-box schema with a multi-zone schema supporting simultaneous farms across `minecraft:overworld`, `minecraft:the_nether`, and `minecraft:the_end`:

```json
{
  "armedDurationSeconds": 0,
  "offlineStartEpochMillis": 0,
  "bankedXpPoints": 0,
  "zones": [
    {
      "name": "main_sugarcane",
      "type": "sugarcane",
      "enabled": true,
      "dimension": "minecraft:overworld",
      "pos1": [10, 64, 10],
      "pos2": [25, 80, 25]
    }
  ]
}
```

### Persistence Rules
* Save `offline_farm.json` immediately on any state change (`add`, `remove`, `toggle`, `pos1`, `pos2`, `run`, `cancel`, `claimxp`, UI actions, and login catch-up).
* When any state change occurs on the server, broadcast an updated sync payload to all connected clients that have the mod installed so their Mod Menu UI stays live.
* Reset `armedDurationSeconds` and `offlineStartEpochMillis` to `0` immediately after distributing yields on login so farms never double-trigger or run when players forget to arm them.

---

## 3. Dedicated Farm Types & Yield Math
Support **10 farm types** (case-insensitive enum `FarmType`). All yield calculations operate on `effectiveSeconds = Math.min(rawElapsedSeconds, armedDurationSeconds)` across the full vertical column (`world.getMinY()` to `world.getMaxY() - 1`) inside `[minX..maxX, minZ..maxZ]`.

### A. Crop / Block-Scanned Farm Type
1. **`sugarcane`**:
   * Force-load chunks intersecting `[minX..maxX, minZ..maxZ]` and count base `Blocks.SUGAR_CANE` plants where `cursor.below()` is **not** `Blocks.SUGAR_CANE`.
   * Yield: `(int) Math.floor(plantCount * 0.000926 * effectiveSeconds)` of `Items.SUGAR_CANE`.

### B. Fixed-Rate Mob / Resource Farm Types
*(Do not scan for mobs or spawners; calculate directly from `effectiveSeconds` per enabled zone using realistic single-cell vanilla farm rates per hour `R_hr`, scaled by `effectiveSeconds / 3600.0`)*:

2. **`iron`**:
   * `Items.IRON_INGOT` at `320/hr` (`0.0889/sec`) + `Items.POPPY` at `80/hr` (`0.0222/sec`).
3. **`gunpowder`**:
   * `Items.GUNPOWDER` at `600/hr` (`0.1667/sec`).
4. **`trident`** (Drowned farm):
   * `Items.ROTTEN_FLESH` at `450/hr` (`0.125/sec`), `Items.COPPER_INGOT` at `55/hr` (`0.0153/sec`), `Items.NAUTILUS_SHELL` at `12/hr` (`0.00333/sec`), plus `Items.TRIDENT` at `3/hr` (`0.000833/sec`, unstacked 1 per slot).
5. **`gold`** (Zombified Piglin farm):
   * `Items.GOLD_NUGGET` at `1800/hr` (`0.50/sec`), `Items.ROTTEN_FLESH` at `900/hr` (`0.25/sec`), `Items.GOLD_INGOT` at `45/hr` (`0.0125/sec`), plus **XP** at `2400 XP pts/hr` (`0.6667/sec`).
6. **`enderman`**:
   * `Items.ENDER_PEARL` at `1400/hr` (`0.3889/sec`), plus **XP** at `3600 XP pts/hr` (`1.0/sec`).
7. **`clay`** (Renewable mud-to-clay or dripstone/mason farm):
   * `Items.CLAY_BALL` at `480/hr` (`0.1333/sec`).
8. **`slime`**:
   * `Items.SLIME_BALL` at `720/hr` (`0.20/sec`).
9. **`raid`**:
   * `Items.EMERALD` at `360/hr` (`0.10/sec`), `Items.REDSTONE` at `240/hr` (`0.0667/sec`), `Items.GLOWSTONE_DUST` at `180/hr` (`0.05/sec`), `Items.GUNPOWDER` at `180/hr` (`0.05/sec`), `Items.SUGAR` at `180/hr` (`0.05/sec`), and `Items.TOTEM_OF_UNDYING` at `6/hr` (`0.00167/sec`, unstacked 1 per slot).
10. **`guardian`**:
    * `Items.PRISMARINE_SHARD` at `1200/hr` (`0.3333/sec`), `Items.PRISMARINE_CRYSTALS` at `600/hr` (`0.1667/sec`), `Items.COD` at `450/hr` (`0.125/sec`), plus **XP** at `2800 XP pts/hr` (`0.7778/sec`).

### C. Virtual XP Banking (`/offlinefarm claimxp`)
* Accumulate XP generated by `gold`, `enderman`, and `guardian` zones into `bankedXpPoints` (cap total stored `bankedXpPoints` at `50000` to prevent integer/level overflow).
* When a player runs `/offlinefarm claimxp`, grant `bankedXpPoints` to the player via `player.giveExperiencePoints((int) bankedXpPoints)`, reset `bankedXpPoints = 0`, save JSON, and sync state to clients.

---

## 4. Storage Detection & Smart Status Readout
1. **Supported Containers:** Scan the full vertical Y-column (`getMinY()` to `getMaxY() - 1`) inside each zone's X-Z footprint for:
   * `ChestBlock` (using double-chest-safe `ChestBlock.getContainer(...)` deduplicated by connected block position, while tracking physical chest block count separately for display).
   * `BarrelBlock` (`BarrelBlockEntity` implementing `Container`).
   * `HopperBlock` (`HopperBlockEntity` implementing `Container`).
2. **Overflow Protection:** Fill partial matching stacks first, then empty slots; if all containers in a zone fill up, discard excess items silently without spawning item entities.
3. **Smart Status Readout (`/offlinefarm status`):**
   * Print global armed hours and banked XP points.
   * For each zone, display: `[ON/OFF] <name> (<type>, <dim>) | Rate: ~<items/hr> items/hr (+<xp/hr> XP/hr) | Storage: <containers> containers (<freeSlots> free slots, ~<maxHoursBeforeFull>h capacity)`.

---

## 5. Client-Server Networking & Mod Menu Config Screen
Use Fabric Networking (`PayloadTypeRegistry` + `ServerPlayNetworking` + `ClientPlayNetworking`) with custom `CustomPacketPayload` records:

1. **Server $\rightarrow$ Client (`SyncFarmStatePayload`):**
   * Sent on player join and whenever server farm state changes. Contains serialized JSON string of `FarmState` plus computed per-zone preview metrics (`itemsPerHour`, `xpPerHour`, `freeSlots`).
2. **Client $\rightarrow$ Server (`FarmActionPayload`):**
   * Sent when the user interacts with the Mod Menu screen. Supports actions:
     * `TOGGLE_ZONE` (`zoneName`)
     * `DELETE_ZONE` (`zoneName`)
     * `SET_ARMED_HOURS` (`hours` float, `0.0` to `24.0`, where `0.0` disarms)
     * `CLAIM_XP`
     * `REQUEST_SYNC`
   * Server validates payload values, updates `FarmState`, saves `offline_farm.json`, and broadcasts `SyncFarmStatePayload` back.
3. **Mod Menu Screen (`OfflineFarmConfigScreen` extending `Screen`):**
   * Hooked via `ModMenuApi` (`getModConfigScreenFactory()`).
   * Displays a clean scrollable list of configured zones showing: Zone Name, Farm Type badge, Dimension, Rate (`items/hr`), Free Storage Slots, a `[ON / OFF]` toggle button, and a `[Delete]` button.
   * Top/bottom controls:
     * An **Armed Offline Cap** slider/stepper (`0.0h` to `24.0h` in `0.5h` steps) + `[Arm / Save]` button.
     * A `[Claim XP (<bankedXpPoints> pts)]` button.
     * Graceful fallback notice if opened from the main title screen before joining a world (`"Join a world or server to manage active farms"`).

---

## 6. Brigadier Commands (`/offlinefarm`)
Keep `.requires(source -> true)` on all commands so any server member can manage zones:

* `/offlinefarm pos1` — Sets temporary corner 1 (`BlockPos` + dimension) for the executing player.
* `/offlinefarm pos2` — Sets temporary corner 2 for the executing player and confirms the 2D X-Z footprint size.
* `/offlinefarm add <name> <type>` — Creates/overwrites a named zone using the player's selected `pos1` and `pos2` and the chosen `FarmType` (with Brigadier tab-completion for all 10 types), immediately scans storage/plants, and syncs to clients.
* `/offlinefarm remove <name>` — Deletes the named zone (with tab-completion of existing zone names).
* `/offlinefarm toggle <name>` — Enables or disables a named zone without deleting its coordinates.
* `/offlinefarm run <hours>` — Float (`0.5` to `24.0`) arming all enabled zones for the next offline session.
* `/offlinefarm cancel` — Disarms the timer (`armedDurationSeconds = 0`, `offlineStartEpochMillis = 0`).
* `/offlinefarm claimxp` — Deposits all `bankedXpPoints` into the executing player's XP bar.
* `/offlinefarm status` — Prints the smart status readout (rates, free slots, max hours before overflow, banked XP, and armed timer).

---

## 7. Deliverables Required from Agent
1. Updated `build.gradle` / `gradle.properties` adding `compileOnly` / `modImplementation` for Mod Menu (matching MC `26.2`, or clean compilation against the Mod Menu API jar/maven) while keeping it optional at runtime.
2. Clean separation between server/common classes (`com.offlinefarm.*`) and client UI classes (`com.offlinefarm.client.*`).
3. Updated `fabric.mod.json` with `"environment": "*"`, `"main"`, `"client"`, and `"modmenu"` entrypoints.
4. Successful `./gradlew.bat build --no-daemon` producing `build/libs/offlinefarm-2.0.0.jar`.