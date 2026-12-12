# CLAUDE.md - AI Assistant Guide for DynamicSpigotSetting

> **Editing this file:** Consider the whole document before changing it — the right section, the right wording, the most essential form for every sentence. **Length limit: 200 lines** — trim or consolidate before adding.

## Project Overview

**DynamicSpigotSetting** is a Paper plugin that watches the server's TPS and, on a timer, sets the item and experience-orb merge radii of every loaded world — larger radii at lower TPS, to cut the entity count.

- **Version**: `1.4-mc26_4`, built from `versionPlugin` + `versionMinecraft` in `build.gradle.kts`; release tags use the same string (`1.3-mc1_21_11`, pre-releases `-beta.N`, no `v` prefix)
- **Target**: Paper 26.4 only — the plugin reaches into server internals, so each Minecraft version needs its own build
- **Package**: `io.github.phateio.dynamicspigotsetting`; author WhiteCat
- **Build**: Gradle + paperweight userdev, Java 25

## Layout

```
build.gradle.kts              # version, dev bundle, toolchain, plugin.yml definition (bukkit {})
gradle/libs.versions.toml     # plugin versions (paperweight, plugin-yml)
.github/workflows/release.yml # builds and attaches the jar to a published release
src/main/java/io/github/phateio/dynamicspigotsetting/
├── MainClass.java            # JavaPlugin entry: TPS timer, reload()
├── Setting.java              # @SettingInfo reflection config loader, "TPS:Radius" parsing
├── command/MainCommand.java   # /dss item|exp [radius], /dss reload (TabExecutor)
├── text/                     # BasicText enum (default messages), TextFormater, TextHelper
└── utils/
    ├── ConfigHelper.java     # YAML load/save
    └── ServerHelper.java     # all server-internals access (TPS, merge radii)
```

There is no `src/main/resources`: `plugin.yml` is generated from the `bukkit {}` block by plugin-yml (`de.eldoria.plugin-yml.bukkit` 0.8.0).

## Runtime Behavior

**Timer** (`MainClass.startTask()`): a `BukkitRunnable` on the main thread whose first run and period are both `Timer_sec` × 20 ticks. Each run reads TPS through `ServerHelper.getTPS()` (`MinecraftServer.getServer().getTPS()[0]`, the 1-minute average), picks a radius from each list, and applies both with `ServerHelper.setItemMerge()` / `setExpMerge()`. `/dss reload` cancels the timer, reloads `lang/message.yml` and `config.yml`, and starts it again.

**Threshold lists** (`"TPS:Radius"`, highest TPS first): `Setting` appends a `-1` sentinel to the parsed TPS array, and entry *i*'s radius applies while TPS is above entry *i+1*'s threshold — first match wins, and the last entry covers everything below. The first entry's TPS is therefore never compared. The defaults `20:0, 15:2, 10:2.5` give radius 0 above 15 TPS, 2 for 10 < TPS ≤ 15, and 2.5 at 10 or below. Entries without exactly one `:` are skipped; a non-numeric part throws `NumberFormatException` out of `loadSetting()`.

**Manual values are temporary**: `/dss item|exp <radius>` writes the same fields as the timer, so the next timer run overwrites it.

**Merge radii on Paper 26.4** (`ServerHelper`): the setters write `level.paperConfig().entities.behavior.mergeRadius.item` / `.experience` on every level in `MinecraftServer.getServer().getAllLevels()`; the getters read the first level. Paper reads these fields live (`ItemEntity` for items, `CraftEventFactory` for experience orbs, whose radius Paper documents as applying when orbs spawn), so a change takes effect immediately. It is runtime-only: Paper's `entities.behavior.merge-radius` in `config/paper-world-defaults.yml` is never written, so after a restart the configured values apply until the first timer run.

**Why 1.4 exists**: 26.4 merged Spigot's world config into Paper's and removed `ServerLevel.spigotConfig`, so 1.3 builds (`spigotConfig.itemMerge` / `expMerge`) throw `NoSuchFieldError ... spigotConfig` on every timer run there. 1.4 was verified on Paper 26.4 build 64: no errors, and the timer sets both radii per config. On each Minecraft bump, re-check every field `ServerHelper` touches against the new dev bundle.

## Configuration

`plugins/DynamicSpigotSetting/config.yml` — missing keys are filled with defaults and saved on every load:

```yaml
Debug: false          # log TPS and both applied radii (WARNING level) on every timer run
Timer_sec: 30
ItemMerge_TPS_Radius: ["20:0", "15:2", "10:2.5"]
ExpMerge_TPS_Radius: ["20:0", "15:1", "10:3.5"]
```

A value of the wrong type (e.g. `Timer_sec: 1.5`) sends a `ConfigLoadError` message to the console and keeps the default.

`plugins/DynamicSpigotSetting/lang/message.yml` holds one key per `BasicText` constant, each a list of strings with `&` color codes and `${Key}` placeholders; missing keys are written back with the defaults (mostly Traditional Chinese). When a list has several strings, `TextFormater` picks **one at random** per message — list entries are variants, not lines.

## Commands and Permissions

`/DynamicSpigotSetting` (alias `/dss`), permission `dynamicspigotsetting.manage` (default: op):

- `/dss item [radius]`, `/dss exp [radius]` — show the current radius, or set it on every world until the next timer run
- `/dss reload` — reload config and messages, restart the timer

## Build

```bash
./gradlew build   # → build/libs/DynamicSpigotSetting-<version>.jar
```

- **Toolchain**: Gradle 9.2.1 wrapper, Kotlin DSL; `settings.gradle.kts` applies the foojay resolver, so a missing Java 25 toolchain is provisioned automatically.
- **Dev bundle**: paperweight userdev `2.0.0-beta.21` with `26.4.build.64-alpha`, assembled from `versionMinecraft` and `paperBuild` in `build.gradle.kts`. 26.4 has only ALPHA builds; bump `paperBuild` to follow them. paperweight `beta.24` requires Gradle ≥ 9.7.1, so upgrading it means bumping the wrapper too.
- **Mappings**: `reobfArtifactConfiguration = MOJANG_PRODUCTION` — the jar ships Mojang-mapped with no reobf step, as Paper runs natively.
- **Memory**: the first build sets up the dev bundle, whose codebook step exceeds Gradle's default 512 MiB heap; `gradle.properties` doesn't raise it, so pass `-Dorg.gradle.jvmargs="-Xmx2g -XX:MaxMetaspaceSize=768m"`.
- **Interrupted setup**: if a setup run is killed midway, delete the stale `~/.gradle/caches/paperweight-userdev/v2/work/runCodebook_*` directory, or the next run fails with "Cannot write to jar file, as it already exists".
- **Leftovers**: the `paper-api` / `spigot` `1.21.10` libraries in `gradle/libs.versions.toml` date from the Maven build and are unreferenced — the dev bundle supplies the API.

## Release

`.github/workflows/release.yml` runs when a GitHub release is published: Temurin JDK 25, `./gradlew build --no-daemon`, then `gh release upload --clobber` of the last `build/libs/*.jar` onto that release. To release, bump `versionPlugin` (plus `versionMinecraft` / `paperBuild` for a new target) and publish a release tagged with the resulting version string.

## Extending

- **Setting**: add a `@SettingInfo(path = "...")` static field to `Setting`, assign its default in `loadSetting()` before `default_load()` runs, and read it as `Setting.field`. The field type must match the YAML value's type.
- **Message**: add a `BasicText` constant (format keys such as `new String[]{"Radius"}` plus default text) and render it with `TextHelper.format(BasicText.X, args...)`; arguments map to keys by position.
- **Subcommand**: append to `MainCommand.FirstLevel` (tab completion reads it) and add a branch in `onCommand()`, which matches by list index.
- **Server internals**: keep all such access in `ServerHelper`, and prefer a Paper API when one exists.

## Testing

There are no automated tests. On a Paper 26.4 server with `Debug: true`, check that the plugin enables cleanly, each timer run logs TPS and both radii, `/dss item` and `/dss exp` read back what was set, and `/dss reload` restarts the timer without errors.
