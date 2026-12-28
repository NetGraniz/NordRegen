# NordRegen

Remove selected redstone devices, minecarts and armor stands from a circle of chunks on Paper or Folia without regenerating terrain.

## Install

1. Build [NordRegen 2.0.3](BUILDING.md) or obtain its release JAR.
2. Stop your Paper or Folia server. Put the JAR in its `plugins` folder. Remove any older NordRegen JAR.
3. Start it to create the settings files.

Supports Minecraft 26.3. Built with Java 25.

**Back up your world first.** Cleanup permanently deletes matching blocks and entities, including their contents. Nothing drops and there is no undo.

## Clean an area

1. Stand in the center chunk and run `/regenchunk`.
2. Check the world, center, radius and chunk count. Hover over the warning to review the removal list. The scan covers the full world height and can remove working machines.
3. Run `/regenchunk confirm` in that same chunk within 45 seconds. The center stays fixed as you move.
4. Use `/regenchunk cancel` to discard your selection or stop your running cleanup. A removal already in progress can finish. Nothing is restored.

Only one operation can run at a time. Only its owner receives chat updates at roughly 33% and 66% of the scan and a final summary. The summary separates skipped chunks from completed chunks. The scan starts at the center and works outwards, one chunk at a time. A chunk unloaded before inspection is skipped. If it unloads during inspection the operation stops. The plugin adds no persistent chunk tickets.

The worker skips slow ticks. A global check stops the job after 30 seconds without progress. At 20 TPS and 256 blocks per tick, 13 loaded chunks of height 384 take at least 4 minutes. Entity enumeration and individual block updates can exceed the soft time budget.

## Permissions

`nordregen.use` allows all three commands. Only operators have it by default.

## Choose what gets removed

Edit `plugins/NordRegen/config.yml` and restart the server.

**Upgrade warning** — A missing `radius-chunks` defaults to 2, including in existing configurations. Set it to 0 before starting to keep single-chunk cleanup. Allowed integer values are 0–4, covering 1, 5, 13, 29 or 49 chunks respectively. A chunk is included when dx² + dz² ≤ radius².

- Check `blocks` and `entities` before use. Defaults include hoppers, dispensers, droppers, pistons, minecarts and armor stands. Never add `PLAYER` or the plugin will disable itself.
- Trapdoors, buttons and pressure plates are included separately. Set `include-trapdoors`, `include-buttons` or `include-pressure-plates` to `false` to keep them.
- Change `confirmation-seconds` if you need more time to review the list.

## License

Current development on `main` is licensed under [GNU GPL v3.0 only](LICENSE). The latest published release remains available under the MIT License stated on its release page.
