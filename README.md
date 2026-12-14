<div align="center">

<img src="assets/JadeBridge.png" alt="JadeBridge logo" width="160">

# JadeBridge

Server-side support for the [Jade](https://github.com/Snownee/Jade) client mod. The current
implementation is Paperweight-based and builds separate target JARs for Minecraft 26.1.2–26.4.
The 1.21-era versions are researched in the compatibility catalogue but are not implemented or
release-ready. This project does not currently provide a universal single JAR.

[![Build][build-badge]][build-link]
[![Code Quality][codefactor-badge]][codefactor-link]
[![Release][release-badge]][release-link]
[![Downloads][downloads-badge]][downloads-link]
[![Stars][stars-badge]][stars-link]
[![Java][java-badge]][java-link]
[![Gradle][gradle-badge]][gradle-link]
[![Paper API][paper-api-badge]][paper-link]
[![License][license-badge]][license-link]

[![bStats Statistics](https://bstats.org/signatures/bukkit/JadeBridge.svg)](https://bstats.org/plugin/bukkit/JadeBridge/34905)

</div>

JadeBridge supplies the server-side data that the Jade client cannot read on its own,
including container contents, brewing progress, beehive contents, animal ownership and
breeding cooldowns. Provider details are version-dependent; see the Jade compatibility notes. Players still need the Jade client mod;
players without Jade are ignored.

JadeBridge uses bStats to collect anonymous, aggregate plugin usage statistics. Set
`bstats.enabled` to `false` in the plugin configuration to opt out.

## Compatibility

Only the four 26.x target implementations are currently in the Gradle build graph. Each is a
separate Paperweight target JAR. The 1.21 rows below are protocol research metadata only and are
not built, published, or supported by current artifacts.

| Target ID | Minecraft | Artifact / status | Jade client protocol era | Java |
| --- | --- | --- | --- | --- |
| `mc1_21` | `1.21` | `catalogue only — not built` | legacy ping v1 | 21 |
| `mc1_21_1` | `1.21.1` | `catalogue only — not built` | legacy ping v1 | 21 |
| `mc1_21_3` | `1.21.3` | `catalogue only — not built` | legacy ping v1 | 21 |
| `mc1_21_4` | `1.21.4` | `catalogue only — not built` | Jade protocol 7 | 21 |
| `mc1_21_5` | `1.21.5` | `catalogue only — not built` | Jade protocol 7 | 21 |
| `mc1_21_6` | `1.21.6` | `catalogue only — not built` | Jade protocol 8 | 21 |
| `mc1_21_7` | `1.21.7` | `catalogue only — not built` | Jade protocol 8 | 21 |
| `mc1_21_8` | `1.21.8` | `catalogue only — not built` | Jade protocol 8 | 21 |
| `mc1_21_9` | `1.21.9` | `catalogue only — not built` | Jade protocol 9 | 21 |
| `mc1_21_10` | `1.21.10` | `catalogue only — not built` | Jade protocol 9 | 21 |
| `mc1_21_11` | `1.21.11` | `catalogue only — not built` | Jade protocol 9 | 21 |
| `mc26_1_2` | `26.1.2` | `JadeBridge-<version>-mc26.1.2.jar` | Jade protocol 9 | 25 |
| `mc26_2` | `26.2` | `JadeBridge-<version>-mc26.2.jar` | Jade protocol 9 | 25 |
| `mc26_3` | `26.3` | `JadeBridge-<version>-mc26.3.jar` | Jade protocol 9 | 25 |
| `mc26_4` | `26.4` | `JadeBridge-<version>-mc26.4.jar` | Jade protocol 9 | 25 |

The normal PR CI build and test workflow passes for the four configured 26.x target JARs. A separate
CI smoke now also runs the **experimental** combined JAR on Paper 1.21.1 and 26.4, verifying adapter
startup/selection and clean shutdown, and on Paper 1.21.3, verifying fail-closed rejection and shutdown.
These tests do not exercise a Jade client. The 1.21.1 path currently implements Jade 15.11.1 legacy
ping, custom block names, and the public `minecraft:mob_growth` and `minecraft:potion_effects` entity
providers; it does not provide full 15.x provider parity. Neither adapter has completed Jade client interaction testing. This experimental artifact
is not a release/install recommendation. Spigot/CraftBukkit/Purpur/Folia compatibility for any version
remains unverified. See [the audit](docs/SINGLE_JAR_AUDIT.md) and
[the staged compatibility roadmap](docs/COMPATIBILITY_ROADMAP.md) for evidence and remaining gates.
Do not install a version outside the four normal build targets unless explicitly conducting the
experimental Paper smoke procedure.

The existing descriptor advertises Folia support, but no Folia runtime compatibility is claimed in this audit.
At startup, JadeBridge verifies `Bukkit.getServer().getMinecraftVersion()` against its compiled target
and disables itself cleanly if the wrong target JAR was installed.

### Folia

The current descriptor declares `folia-supported: true` and the implementation calls Folia-aware
scheduler/ownership APIs. This is not a substitute for testing: no Folia server was started for this
compatibility audit, and Folia runtime support is not verified. The same caution applies to Purpur,
Spigot, and CraftBukkit.

## Installation

1. Download the `JadeBridge-<version>-mc<minecraft>.jar` matching your server's exact Minecraft version
   from [Modrinth][modrinth-link] or [GitHub Releases][release-link], or build it from source.
2. Put that single JAR in the server's `plugins` directory.
3. Start or restart the server.
4. Make sure players have the matching Jade client mod installed for that Minecraft version.

On first startup, JadeBridge creates `plugins/JadeBridge/config.yml`.

## Update Checker & Modrinth Versioning

- **Plugin version (`paper-plugin.yml`)**: plain `MAJOR.MINOR.PATCH` (for example `1.1.0`).
- **GitHub Releases**: one tag `v<PLUGIN_VERSION>` attaching all target JARs (`JadeBridge-<PLUGIN_VERSION>-mc<MINECRAFT_VERSION>.jar`).
- **Modrinth Releases**: one release entry per target JAR with `version_number` `<PLUGIN_VERSION>+mc<MINECRAFT_VERSION>`
  (for example `1.1.0+mc26.3`), `version_type: "release"`, exact `game_versions` (`["26.3"]`), and loaders `["paper", "purpur", "folia"]`.
- **Compatibility-aware `/jadebridge update`**: queries Modrinth for the server's exact `Bukkit.getServer().getMinecraftVersion()`,
  validates `version_type == "release"`, exact `game_versions` membership, and SemVer precedence (ignoring `+mc...` build metadata while
  still accepting legacy `X.Y.Z` releases with matching `game_versions`). A newer plugin release published only for another Minecraft
  version is never offered as an update.

## Commands

Every command requires the `jadebridge.admin` permission, which defaults to operators. Grant it
to other roles through your permissions plugin.

| Command | Description |
| --- | --- |
| `/jadebridge status` | Show the server/target Minecraft version, protocol version, active sessions and request counters |
| `/jadebridge providers` | List registered block and entity providers |
| `/jadebridge reload` | Reload the configuration and reset request counters |
| `/jadebridge update` | Check the latest stable Modrinth release compatible with this server's exact Minecraft version |
| `/jadebridge debug` | Show the current debug setting |
| `/jadebridge debug on` | Enable debug logging |
| `/jadebridge debug off` | Disable debug logging |

## Configuration

```yaml
enabled: true
debug: false
bstats:
  enabled: true
rate-limit:
  block-requests: 20
  entity-requests: 20
max-position-deviation: 21
config-overrides: {}
```

- `enabled` controls whether Jade messages are handled.
- `debug` enables additional request and provider error logging.
- `bstats.enabled` controls anonymous aggregate metrics. Set it to `false` to disable
  JadeBridge's bStats reporting. Restart the server for this setting to take effect.
- `rate-limit.block-requests` and `rate-limit.entity-requests` set per-player request limits per
  second. New Jade sessions use the configured values; existing sessions keep their current limits.
- `max-position-deviation` is the extra distance allowed by the server-side reach check, in blocks.
  Jade registers this as a game rule in its own server implementation, but Paper plugins cannot add
  that game rule after registry initialization. This value takes effect when the configuration is
  reloaded.
- `config-overrides` sends values to the Jade client during its handshake. Keys are Jade config
  IDs; supported values are booleans, numbers and strings.

For example:

```yaml
config-overrides:
  'minecraft:entity_health': true
  'minecraft:potion_effects.limit': 4
```

## Build and test

Use JDK 25 to build the four configured 26.x targets. The 1.21 catalogue entries are excluded from builds until their adapters exist:

```bash
./gradlew clean build
```

Or build and test one configured target, for example `buildMc26_3`:

```bash
./gradlew buildMc26_3
```

On Windows, run `gradlew.bat clean build` in PowerShell or Command Prompt. Target definitions live in
`gradle/targets.gradle`, and each configured subproject (for example `:targets:mc26_3`) compiles independently against its own [Paperweight Userdev](https://docs.papermc.io/paper/dev/userdev/)
bundle. No running Minecraft server is needed for the unit tests.

All distributable JARs are collected into `build/libs/` alongside the generated Modrinth metadata manifest
at `build/modrinth/release-manifest.json`.

### Publishing Releases

- **GitHub Releases**: run the **Release** workflow manually (`workflow_dispatch`). It validates the Gradle
  `X.Y.Z` version, runs `clean build`, verifies that every target JAR from `build/modrinth/release-manifest.json`
  is present, and attaches all target JARs to tag `v<version>`.
- **Modrinth Releases**: upload each target JAR in `build/libs/` as a separate Modrinth version entry using
  the exact `version_number`, `game_versions`, `loaders` and `version_type` fields generated in
  `build/modrinth/release-manifest.json`.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — multi-target layout, lifecycle, request flow and security checks
- [Protocol notes](docs/JADE_PROTOCOL.md) — channels, payloads and handshake ordering across Minecraft 26.1.2–26.4
- [Feature matrix](docs/JADE_FEATURE_MATRIX.md) — server-side providers and per-version differences
- [Jade version notes](docs/JADE_VERSION.md) — verified Paper bundles, Jade versions and target matrix

## Limitations

- The plugin implements server-side data only. Jade's client-side overlays and features that can be
  derived from vanilla client data remain the client's responsibility.
- Paper plugins cannot register Jade's `jade:max_position_deviation` game rule after the game-rule
  registry is frozen, so JadeBridge exposes the value through its own configuration instead.
- Access to a small number of private Minecraft members uses reflection. Those lookups may need
  updates when Minecraft changes its internal implementation.

## License

JadeBridge is released under the MIT License. See [LICENSE](LICENSE).

[build-badge]: https://img.shields.io/github/actions/workflow/status/DarkSpirit006/JadeBridge/build.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=Build
[build-link]: https://github.com/DarkSpirit006/JadeBridge/actions/workflows/build.yml
[codefactor-badge]: https://img.shields.io/codefactor/grade/github/DarkSpirit006/JadeBridge?style=for-the-badge&logo=codefactor&logoColor=white&label=Code%20Quality
[codefactor-link]: https://www.codefactor.io/repository/github/darkspirit006/jadebridge
[release-badge]: https://img.shields.io/github/v/release/DarkSpirit006/JadeBridge?style=for-the-badge&logo=github&logoColor=white&label=Release
[release-link]: https://github.com/DarkSpirit006/JadeBridge/releases/latest
[downloads-badge]: https://img.shields.io/modrinth/dt/jadebridge?style=for-the-badge&logo=modrinth&logoColor=white&label=Downloads
[downloads-link]: https://modrinth.com/plugin/jadebridge
[modrinth-link]: https://modrinth.com/project/jadebridge
[stars-badge]: https://img.shields.io/github/stars/DarkSpirit006/JadeBridge?style=for-the-badge&logo=github&logoColor=white&label=Stars
[stars-link]: https://github.com/DarkSpirit006/JadeBridge/stargazers
[java-badge]: https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FDarkSpirit006%2FJadeBridge%2Frefs%2Fheads%2Fmain%2Fbuild.gradle&search=JavaLanguageVersion%5C.of%5C%28%28%5Cd%2B%29%5C%29&replace=%241%2B&style=for-the-badge&logo=openjdk&logoColor=white&label=Java&color=f89820&cacheSeconds=300
[java-link]: https://adoptium.net/temurin/
[gradle-badge]: https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FDarkSpirit006%2FJadeBridge%2Frefs%2Fheads%2Fmain%2Fgradle%2Fwrapper%2Fgradle-wrapper.properties&search=gradle-%28%5B0-9.%5D%2B%29-bin&replace=%241&style=for-the-badge&logo=gradle&logoColor=white&label=Gradle&color=0f6b78&cacheSeconds=300
[gradle-link]: https://gradle.org/
[paper-api-badge]: https://img.shields.io/badge/Paper%20API-26.1.2--26.4-33b5e5?style=for-the-badge&logo=papermc&logoColor=white
[paper-link]: https://papermc.io/
[license-badge]: https://img.shields.io/github/license/DarkSpirit006/JadeBridge?style=for-the-badge&logo=opensourceinitiative&logoColor=white&label=License
[license-link]: LICENSE
