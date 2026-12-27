# Create: Cobblestone No Limit

Add generator types from Minecraft's pause menu. This is a new implementation for Minecraft 1.21.1 and NeoForge. It registers no commands.

## Installation

Use Java 21, NeoForge 21.1.205 or later in the 21.1 series, Create 6.0.x and [Create: Cobblestone 1.5.1](https://modrinth.com/mod/create-cobblestone/version/yJiZnWZD) with their dependencies. Install the same No Limit JAR on the server and each client. Replace any previous No Limit JAR before launching.

Back up existing worlds before upgrading. Keep existing datapacks if you want to retain the generator types they define. Version 2 stores new entries separately and does not import old saved data.

## Adding a generator

1. Press Esc and select **Generator Types** in the top left.
2. Review your custom types or select **+ Add type**. Scroll with the mouse wheel or drag the scrollbar. Search by translated block name or registry ID, for example `minecraft:diamond_block`.
3. Click a row to add it. Existing entries are marked **✓ Added**. Choose **My types** to return to the overview.
4. To remove a custom type, select its row and press **Delete**. Built-in and datapack types are protected.

Opening the editor resumes a single-player world. The owner can add blocks without cheats. Dedicated servers and LAN guests require membership in the server's OP list. Access is checked on the server for every submission. Reopen the menu after gaining OP.

New entries use the parent mod's default stress, speed and storage. The server updates the active generator registry and sends its updated list to all connected clients immediately. Adding a block requires no restart or manual reload. Blocks without an item form are excluded.

The file `create_cobblestone_no_limit.txt` in each world's root stores one block ID per line. Version 2.1 reads the same file as 2.0. Update both the server and clients together because the network format has changed.

## Building

Run `./gradlew build` on Linux or macOS, or `gradlew.bat build` on Windows with a Java 21 JDK. The JAR is under `build/libs/`. The first run downloads Minecraft and NeoForge development dependencies.

## In-game verification

- In a new survival world with cheats off, add a diamond block. Check a mechanical generator accepts it and produces output, then reopen the world and check again.
- Join a dedicated server with an OP and a regular player. Confirm the regular player sees the access warning. Add a block as OP and check both players can use it without reconnecting.
- Remove OP while the menu is open. The next submission should be rejected. Check an existing type cannot be added twice.
