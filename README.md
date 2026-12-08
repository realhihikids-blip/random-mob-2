# Random Morph (Fabric, Minecraft 26.3)

Every minute (configurable) you turn into a random mob: its max health, hitbox size and a few abilities.
You keep your inventory and can mine and fight as a normal player.

## Visual morph (you look like the mob)
Install the **Identity 2 (Morph)** mod for 26.3 (and its required mods) next to this mod.
Random Morph then picks a random mob on the timer and tells Identity to morph you, so you get the mob model,
health, size and abilities (V / B keys). Without Identity the mod still works, but you keep the player model.

## Commands
- `/morph random` – roll a random mob now
- `/morph set <mob>` – become a specific mob, e.g. `/morph set enderman`
- `/morph reset` – back to normal player
- `/morph interval <seconds>` – change auto-switch time (e.g. 60 or 300)
- `/morph on` / `/morph off` – enable / disable auto-switch

## Abilities
- Enderman: right-click with an empty hand to teleport where you look
- Fish, squid, dolphin, axolotl: breathe underwater, slowly die on land
- Fire-immune mobs: fire resistance
- Chicken, parrot, bat, bee, allay, phantom, vex: slow falling

## Build
Push to GitHub, open the **Actions** tab, open the latest run, download the `random-morph-jar` artifact.
Use the jar that does NOT end in `-sources`.
Requires Fabric Loader 0.20.1+, Fabric API and Java 25.
