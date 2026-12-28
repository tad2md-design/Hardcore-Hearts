# Hardcore Hearts

A Fabric mod for Minecraft Java 26.4.1.

## Planned behavior
- Automatically prevent a player's death in Hardcore worlds.
- Keep the player's inventory, armor, experience, and Ender Chest contents.
- Return the player to their bed respawn point, or the world spawn if no valid bed spawn exists.
- Remove one full heart (2 health points) from maximum health per death.
- Eating an enchanted golden apple restores one full heart (2 health points).
- Keep the world in Hardcore mode; no manual respawn button.

## Build
Requires JDK 25 and Gradle 9.8.

```bash
gradle build
```

The distributable mod JAR will be in `build/libs/`.

## Status
Project setup is being prepared. The mod must be built and tested in Minecraft before it should be considered ready for a real Hardcore world. Back up worlds before testing.
