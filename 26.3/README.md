# NotEnoughFakepixel for Minecraft 26.3

**1.2.6-dev.2+mc26.3** adapts the upstream 1.21.10 Fabric development release to Minecraft Java 26.3. It translates SDL mouse buttons and keyboard input for the bundled MoulConfig editor and legacy NEF handlers. New screens use 26.3 input directly. It also adds command completion and a built-in item and recipe browser.

Use Minecraft Java 26.3, Java 25 or newer, Fabric Loader 0.19.5 and Fabric API `0.164.0+26.3`. Replace the older NEF JAR in `mods`. Keep `config/notenoughfakepixel.json` to retain your settings. The item browser works independently of Aetheria.

## Controls

- Press **P** or use `/nef` for settings. Press **Tab** after `/nef ` or `/notenoughfakepixel ` for categories and commands. Start typing a setting, such as `/nef Enable stat`, then press Tab and Enter to jump to that option.
- The item list is on by default in the survival inventory and regular SkyBlock chests. In narrow windows, click **Items**. Use `/nef Item List` to change visibility and hotkeys or open the viewer. You can always use `/nef items` even with the sidebar off.
- Click the search field or press **Ctrl+F**. Search by item name or SkyBlock ID. Right-click the field to clear it. Press Enter to open the first match.
- Left-click a result or press **R** over an item for recipes. Right-click or press **U** for uses. Follow ingredients and outputs to related recipes. Scroll over the list or recipe to change pages. Use **Backspace** or **Esc** to go back.
- Try `/nef recipe Hyperion` or `/nef uses ASPECT_OF_THE_END`. Both command names support Tab completion for item names and IDs.

The browser indexes [a pinned public SkyBlock snapshot](https://github.com/aetheria-org/Aetheria-REPO/blob/584b2397526b1a836517fe7b4d6c15d1fc7d6ad8/itemData/itemData.json). It includes 8,230 entries and 2,469 crafting layouts, plus forging, shop, trade, pet upgrade and drop information. These reference values can differ from live Fakepixel. Missing recipes are labeled in the viewer. The JAR contains a compact index and does not fetch the catalog at runtime. Custom heads use Minecraft's skin service and have labeled fallbacks when offline.

The [upstream NEF data snapshot](https://github.com/davidbelesp/NotEnoughFakepixel-REPO/tree/f9a3cb474d7ac2897d76d1b0fa1260f15ae624de/data) supplies offline defaults for accessories, pets and Fairy Soul coordinates. A valid local cache takes precedence. NEF still refreshes its data from upstream and never writes the bundled defaults over an existing cache.

## Build

Use JDK 25 or newer and Python 3.11 or newer. Gather the upstream Fabric release `[1.21.10] fabric-notenoughfakepixel-1.2.6-dev.1.jar`, Yarn `1.21.10+build.3` merged mappings, and the Mojang 1.21.10 client mappings. The builder checks those inputs, the catalog, the 26.3 game and Fabric API against pinned digests. To build offline, provide the linked snapshot with `--catalog /path/to/itemData.json`.

- [Upstream releases](https://github.com/im2pb/NotEnoughFakepixel/releases) and [Fabric sources](https://github.com/im2pb/NotEnoughFakepixel/tree/1.21-refactor)
- [Yarn 1.21.10+build.3 merged mappings](https://maven.fabricmc.net/net/fabricmc/yarn/1.21.10%2Bbuild.3/yarn-1.21.10%2Bbuild.3-mergedv2.jar)
- [Mojang 1.21.10 client mappings](https://piston-data.mojang.com/v1/objects/7e62354a697f95cf5e7d5981face0583676a9ef7/client.txt)
- [Fabric API release files](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.164.0%2B26.3/)

Put the 26.3 `minecraft-client.jar`, its Java runtime libraries, Fabric Loader 0.19.5, Fabric Loader's ASM dependencies, and Sponge Mixin in a single directory. These are available in the Fabric Loom and Gradle caches of a 26.3 project. From `26.3/`, run the following command with your local paths.

```text
python build.py --base "[1.21.10] fabric-notenoughfakepixel-1.2.6-dev.1.jar" --yarn "yarn-1.21.10+build.3-mergedv2.jar" --mojang client.txt --fabric-api "fabric-api-0.164.0+26.3.jar" --runtime-libraries /path/to/26.3-libraries
```

The default output is `build/notenoughfakepixel-1.2.6-dev.2-mc26.3.jar`. Pass `--output` to change it.

## Client integration checks

The optional test runner creates two disposable instances under a new output directory. It needs a graphical desktop, the build inputs above, the game's native libraries for your platform in the runtime directory, and a cached Minecraft assets directory. Supply `--asset-index` if your index differs from Loom's `26.3-34`. The test runs at 960×600 with a 2× GUI. Leave the test windows untouched.

```text
python tests/run.py --mod build/notenoughfakepixel-1.2.6-dev.2-mc26.3.jar --fabric-api "fabric-api-0.164.0+26.3.jar" --runtime-libraries /path/to/26.3-libraries --assets /path/to/assets --graphics-backend VULKAN --output build/client-check
```

The first client clicks settings and saves them. The second client reads that config and verifies persistence. Both check chat completion, catalog lookups, inventory input, F7 detection and terminal updates. Review `console.txt` and `screenshots` in each instance for rendering and interaction results. A separate test-only mod feeds simulated server inputs to the multiplayer tracker in a local world. It is excluded from the distributed JAR. These checks do not connect to Fakepixel.

The port retains the upstream LGPL-3.0-or-later license and includes it in the built JAR. Minecraft binaries and mapping files are supplied at build time.
