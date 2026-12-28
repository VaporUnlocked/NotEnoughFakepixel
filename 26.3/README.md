# NotEnoughFakepixel for Minecraft 26.3

This Fabric port uses the upstream 1.2.6 development build for Minecraft 1.21.10 as its base. The Java sources and bytecode rewrites in this directory adapt the mod to 26.3, including the HUD, inventory, key and mouse input, and world rendering.

Run the resulting JAR on Minecraft Java 26.3 with Fabric Loader 0.19.5 and Fabric API `0.164.0+26.3`. The build uses JDK 25 or newer and Python 3.11 or newer.

## Build

Gather the upstream Fabric release `[1.21.10] fabric-notenoughfakepixel-1.2.6-dev.1.jar`, the Yarn `1.21.10+build.3` merged mappings, and the Mojang 1.21.10 client mappings. The builder checks those inputs and the 26.3 game and Fabric API files against pinned digests.

- [Upstream NotEnoughFakepixel releases](https://github.com/davidbelesp/NotEnoughFakepixel/releases)
- [Yarn 1.21.10+build.3 merged mappings](https://maven.fabricmc.net/net/fabricmc/yarn/1.21.10%2Bbuild.3/yarn-1.21.10%2Bbuild.3-mergedv2.jar)
- [Mojang 1.21.10 client mappings](https://piston-data.mojang.com/v1/objects/7e62354a697f95cf5e7d5981face0583676a9ef7/client.txt)
- [Fabric API release files](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.164.0%2B26.3/)

Put the 26.3 `minecraft-client.jar`, its Java runtime libraries, Fabric Loader 0.19.5, Fabric Loader's ASM dependencies, and Sponge Mixin in a single directory. These are available in the Fabric Loom and Gradle caches of a 26.3 project. From `26.3/`, run the following command with your local paths.

```text
python build.py --base "[1.21.10] fabric-notenoughfakepixel-1.2.6-dev.1.jar" --yarn "yarn-1.21.10+build.3-mergedv2.jar" --mojang client.txt --fabric-api "fabric-api-0.164.0+26.3.jar" --runtime-libraries /path/to/26.3-libraries
```

The JAR goes to `build/notenoughfakepixel-1.2.6-dev-mc26.3.jar` by default. Pass `--output` to set the destination.

The port retains the upstream LGPL-3.0-or-later license and includes it in the built JAR. Minecraft binaries and mapping files are supplied at build time.
