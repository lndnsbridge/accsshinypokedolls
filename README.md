# ACCSShinyPokedolls

**Version 1.0.0** — a server-side Minecraft **1.21.1 Fabric** compatibility mod for **ACCS (a CRAZY cobblemon server)**, a Minecraft server.

Use a Shiny Cookie on a placed Pokeblocks PokéDoll to turn it into its existing shiny variant without opening the Pokémon party-selection menu. The bridge changes only the targeted doll and leaves normal Shiny Cookie use on air and Pokémon intact.

## Supported environment

| Dependency | Version |
| --- | --- |
| Java | JDK 21 |
| Minecraft | 1.21.1 |
| Fabric Loader | 0.17.2 or newer |
| Fabric API | Validated with 0.116.6+1.21.1 |
| Cobblemon | 1.8.2 (required exactly) |
| Cobblemon: Shiny Cookie | 0.2.1 (required exactly) |
| Pokeblocks | 1.5.0-1.21.1 (required exactly) |
| GeckoLib | Validated with 4.9.3; Pokeblocks requires at least 4.7.3 |

The bridge needs no additional client mod or resource pack. Players still need the original client mods and assets required by the installed mod environment. No proxy, database, Discord bot, or external service is required by this bridge.

## Implemented behavior

- Supports 164 native normal/shiny doll pairs, including gigantic, animated, posed, and special doll variants.
- Consumes exactly one cookie after successful survival conversion; creative conversion is free.
- Rejects already-shiny and unsupported dolls without consuming cookies or opening the party menu.
- Preserves block-state properties and supported block-entity data/components, using native shiny blocks, items, rendering, persistence, and drops.
- Handles sneaking and either hand, checks permissions/cooldowns, and respects vanilla restrictions and Fabric block-interaction denials.
- Uses two narrow interaction-manager Mixins; no polling and no changes to the original mods or actual Pokémon storage.

No unreleased or planned features are currently documented.

## Repository layout

This is one Fabric component with one version and release lifecycle, so it lives at the repository root. There are no separate platform or service repositories needed for this feature.

```text
src/main/          Bridge source, metadata, Mixins, and native doll mappings
src/test/          Fast mapping checks
src/gametest/      Isolated full-stack interaction and restart tests
examples/          Portable message configuration template
gradle/wrapper/    Gradle 8.12.1 wrapper, including its required bootstrap JAR
libs/              Dependency instructions; local mod JARs are ignored
scripts/           Optional local integration-test runner for Windows
```

## Dependencies and build

Install JDK 21, make it available through `JAVA_HOME`, and obtain the original **Pokeblocks 1.5.0-1.21.1 JAR** from its author. Place it at `libs/pokeblocks-1.5.0-1.21.1.jar`. The original mod is needed for compilation and is neither committed nor bundled into the bridge.

The wrapper downloads Gradle. Gradle resolves Minecraft, Fabric, permissions, and Adventure messaging libraries from the public repositories declared in `settings.gradle` and `build.gradle`. The build uses Fabric Loom 1.10.5 and Yarn 1.21.1+build.3.

Linux/macOS:

```sh
./gradlew check remapJar
```

PowerShell:

```powershell
.\gradlew.bat check remapJar
```

cmd.exe:

```bat
gradlew.bat check remapJar
```

Use `--offline` only after dependencies are cached. The version is defined in `gradle.properties`. Output: `build/libs/[ACCS] ShinyPokedolls 1.0.0.jar`.

`release` runs validation and creates the local production JAR. All public build/release tasks operate locally; none publish to a share, install mods, contact private infrastructure, or restart services.

## Install and configure

1. Back up the server world and configuration before changing installed mods.
2. Place the production bridge JAR in the dedicated server's `mods/` directory alongside the exact Cobblemon, Shiny Cookie, and Pokeblocks versions above, Fabric API, and compatible GeckoLib.
3. Start the server normally. The bridge creates `config/ACCS/ACCSShinyPokedolls.json` if absent.
4. Edit the three message values and restart to load changes. See [the safe configuration example](examples/ACCSShinyPokedolls.json).

Messages support MiniMessage, or legacy-only strings using `&`/`§` formatting. Empty strings disable individual messages. Malformed configuration fails startup without overwriting the file. Preserve existing customized configuration; the example contains only defaults.

Permission `accsshinypokedolls.use` is **allowed by default**. Revoke it through a compatible Fabric permissions provider, such as LuckPerms, to restrict conversion. Fabric Permissions API is included with the bridge.

The shiny variant is stored using Pokeblocks' native block/item identity. Other persistent data remains in the normal Minecraft world and existing mod files; the bridge adds no database or separate player-data store. No credentials are needed. Keep server backups, logs, worlds, and mutable configuration out of source control.

## Tests and limitations

`check` runs the fast mapping checks. `remapGameTestJar` builds a separate test mod, which is never included in the production bridge JAR.

For the optional Windows full-stack tests, place all four original mod JARs listed in [libs/README.md](libs/README.md) into `libs/`, then run from PowerShell:

```powershell
.\scripts\Test-Integration.ps1
```

Or from cmd.exe:

```bat
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\Test-Integration.ps1
```

The script uses `JAVA_HOME` and the standard user Gradle cache, or explicit `-JavaHome` and `-GradleCache` arguments. Add `-Offline` to use cached build dependencies; first-time test-server setup still needs network access to the official Fabric installer and libraries.

The runner creates a **disposable local `runtime-test/` world** and starts two independent headless GameTest processes: one exercises all 164 mappings, consumption, protections, original party/Pokémon behavior, metadata, and shiny drops; the second reloads a converted doll from disk to check restart persistence. It uses the unmodified runtime mod JARs to avoid remapping Cobblemon through an older development toolchain. Both processes stop automatically. Reports and logs go under `build/` and are ignored by Git. This runner is for a disposable checkout, never an existing server directory.

Headless tests do not prove on-screen textures, immediate visual updates to nearby clients, or compatibility with every server's claim/protection mods. Check those in-game in the intended environment. A source build or local test run does not imply production installation or activation.
