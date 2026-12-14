# Offline Farm

**Built for Aternos, exaroton & sleeping servers.**

You know the pain. You spend a whole weekend building the perfect sugarcane farm, the server goes to sleep, and it sits there doing absolutely nothing until someone logs back in. Chunks unload, farms freeze, and your hard work makes zero progress.

Offline Farm fixes that. Set up your farms, "arm" them before you log off, and when you come back your chests are full of the stuff they would've made while you were gone.

## What it does

- **10 farm types supported:** Sugarcane, Iron, Gunpowder, Trident, Gold, Enderman, Clay, Slime, Raid and Guardian. Yes, even the cursed ones.
- **XP banking:** XP farms don't just vanish. Your offline XP gets stored up and you grab it whenever you want with `/offlinefarm claimxp`.
- **Full column scanning:** The mod scans the whole Y column, bedrock to build limit, so tall farms and weird multi-level builds are covered. No fiddling with exact coordinates.
- **Auto storage detection:** Chests, barrels and hoppers are picked up automatically. Build your farm the way you normally would.

## Optional Mod Menu Config Screen

Install **[Mod Menu](https://modrinth.com/mod/modmenu)** on your client to manage everything visually without typing commands:

* Toggle individual zones **ON** or **OFF**, or delete old zones with one click

* Drag the **Armed Cap** slider (`0.5h` to `24.0h`) and see a **live preview** of how many chest slots will fill up before you log off

* Claim banked XP directly from the menu

*(Server-only friendly: friends without Mod Menu or the client mod installed can still join and use all `/offlinefarm` chat commands normally.)*

## Smart Storage & Overflow Protection

Chests (including full double-chest support), barrels, and hoppers inside your zone's footprint are detected automatically. Items merge into partial stacks first before filling empty slots. Any overflow beyond your container capacity is safely discarded without spawning dropped item entities—keeping your server completely lag-free.

## Not a cheat button

Offline farming can get busted fast, so there are armed hour caps built in. Pick anywhere from **0.5h to 24h**. It's meant to cover the gap while the server is asleep, not replace actually playing. Works fine for survival SMPs.

## Who it's for

- Aternos / exaroton / any host that shuts down when empty
- Small friend-group survival servers
- Anyone tired of coming back to a farm that did nothing

## Setup

1. Install the mod (Fabric + Mod Menu for the config screen)
2. Mark your farm's footprint with `/offlinefarm pos1` and `/offlinefarm pos2` 
3. Pick your offline window (0.5h–24h) in chat or the Mod Menu screen
4. Arm it with: `/offlinefarm run [hours]` before you log off
5. Come back and collect

## Commands

| Command | Description |
| :--- | :--- |
| `/offlinefarm pos1` / `pos2` | Set opposite corners of your farm's X-Z footprint |
| `/offlinefarm add <name> <type>` | Create or update a named farm zone |
| `/offlinefarm remove <name>` | Delete a saved zone |
| `/offlinefarm toggle <name>` | Enable or disable a zone without losing its coordinates |
| `/offlinefarm run <hours>` | Arm all enabled zones for `0.5` to `24.0` hours |
| `/offlinefarm cancel` | Disarm the active timer |
| `/offlinefarm claimxp` | Absorb banked XP points into your XP bar |
| `/offlinefarm status` | View rates, free storage slots, max safe hours, and timer status |![Returning after 5 hours, the farm added the 5hour worth of sugarcane](https://cdn.modrinth.com/data/cached_images/a4165972fcbecb14b7821886a42a6001eee478fa.png)

## Requirements

* **Minecraft:** 26.2 (Fabric Loader + Fabric API)

* **Server:** Required (works in Singleplayer and on dedicated/sleeping servers)

* **Client:** Optional (only needed if you want the Mod Menu config screen)

## Feedback & Suggestions

Found a bug or want another farm type added in V3? Drop a comment or open an issue on GitHub!

*Not affiliated with Aternos or exaroton.*
