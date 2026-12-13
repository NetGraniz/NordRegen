# NordRegen

Remove selected redstone devices, minecarts and armor stands from one chunk on Paper or Folia without regenerating terrain.

## Install

1. Download [NordRegen-2.0.2.jar](https://github.com/NetGraniz/NordRegen/releases/download/v2.0.2/NordRegen-2.0.2.jar).
2. Stop your Paper or Folia server. Put the JAR in its `plugins` folder. Remove any older NordRegen JAR.
3. Start it to create the settings files.

Supports Minecraft 26.3. Built with Java 25.

**Back up your world first.** Cleanup permanently deletes matching blocks and entities, including their contents. Nothing drops and there is no undo.

## Clean a chunk

1. Stand in the chunk and run `/regenchunk`.
2. Check the coordinates and removal list. The plugin removes working machines too.
3. Run `/regenchunk confirm` in the same chunk within 45 seconds. To cancel before starting, run `/regenchunk cancel`.

Only one cleanup can run at a time. It can take tens of seconds. Cancel cannot stop a running cleanup.

## Permissions

`nordregen.use` allows all three commands. Only operators have it by default.

## Choose what gets removed

Edit `plugins/NordRegen/config.yml` and restart the server.

- Check `blocks` and `entities` before use. Defaults include hoppers, dispensers, droppers, pistons, minecarts and armor stands. Never add `PLAYER` or the plugin will disable itself.
- Trapdoors, buttons and pressure plates are included separately. Set `include-trapdoors`, `include-buttons` or `include-pressure-plates` to `false` to keep them.
- Change `confirmation-seconds` if you need more time to review the list.

## License

Current development on `main` is licensed under [GNU GPL v3.0 only](LICENSE). The latest published release remains available under the MIT License stated on its release page.
